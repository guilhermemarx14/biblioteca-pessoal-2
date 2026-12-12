package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.guilhermemarx14.biblioteca_pessoal_2.client.ClienteMcpBooks;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

import jakarta.annotation.PreDestroy;

/**
 * Obtém a URL da imagem da capa de um livro. Tenta, nesta ordem: o servidor MCP Books (registros do Internet
 * Archive), o Open Library e a busca direta no Internet Archive. Do Archive só se aceita uma imagem que seja capa de
 * verdade, e não o ícone genérico que ele devolve para itens sem capa.
 */
@Component
public class ObterCapaLivroUseCase {

	private static final String FONTE = "archive";
	private static final String URL_ARCHIVE = "https://archive.org";
	private static final String URL_CAPA = URL_ARCHIVE + "/services/img/";
	private static final String URL_OPEN_LIBRARY = "https://openlibrary.org/search.json";
	private static final String URL_CAPA_OPEN_LIBRARY = "https://covers.openlibrary.org/b/id/";
	private static final String USER_AGENT = "biblioteca-pessoal/1.0";
	private static final int MAXIMO_CANDIDATOS = 3;
	private static final int TAMANHO_MINIMO_CAPA = 3000;

	private final ClienteMcpBooks clienteMcpBooks;
	private final LivroService livroService;
	private final RestClient http;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	// Busca mais recente de cada consulta: enquanto em andamento é reaproveitada. Concluída, a da página (que grava) é
	// entregue uma vez e liberada; a de quem espera o resultado é substituída por uma nova
	private final Map<Chave, CompletableFuture<Optional<String>>> capas = new ConcurrentHashMap<>();

	@Autowired
	public ObterCapaLivroUseCase(ClienteMcpBooks clienteMcpBooks, LivroService livroService) {
		this(clienteMcpBooks, livroService, RestClient.builder());
	}

	ObterCapaLivroUseCase(ClienteMcpBooks clienteMcpBooks, LivroService livroService,
			RestClient.Builder restClientBuilder) {
		this.clienteMcpBooks = clienteMcpBooks;
		this.livroService = livroService;
		this.http = restClientBuilder.build();
	}

	/** Dados do livro usados na busca. */
	private record Consulta(String titulo, List<String> autores, String isbn) {

		String textoLivre() {
			return (titulo + " " + String.join(" ", autores)).strip();
		}
	}

	/** Chave das buscas em andamento: a mesma consulta pode estar rodando com e sem gravação. */
	private record Chave(Consulta consulta, boolean gravar) {
	}

	public Optional<String> executar(Livro livro) {
		return buscar(montarConsulta(livro));
	}

	/**
	 * Devolve a imagem já gravada no livro ou, se não houver, inicia a busca em segundo plano (ou devolve a já
	 * iniciada, pois subir o servidor MCP é lento) e grava a imagem encontrada no livro ao terminar. Serve a quem não
	 * espera pelo resultado. A consulta é montada na thread chamadora, pois os autores do livro são carregados sob
	 * demanda.
	 */
	public CompletableFuture<Optional<String>> executarEmSegundoPlano(Livro livro) {
		return iniciar(livro, true);
	}

	/**
	 * Como {@link #executarEmSegundoPlano}, mas sem gravar: quem espera o resultado deve gravá-lo na própria thread. O
	 * banco tem uma única conexão, que a thread da requisição mantém enquanto aguarda; gravar de outra thread nesse
	 * período trava até o tempo da conexão esgotar.
	 */
	public CompletableFuture<Optional<String>> buscarEmSegundoPlano(Livro livro) {
		return iniciar(livro, false);
	}

	private CompletableFuture<Optional<String>> iniciar(Livro livro, boolean gravar) {
		Consulta consulta = montarConsulta(livro);
		if (livro.getImagem() != null && !livro.getImagem().isBlank()) {
			return CompletableFuture.completedFuture(Optional.of(livro.getImagem()));
		}

		Long id = livro.getId();
		@SuppressWarnings("unchecked")
		CompletableFuture<Optional<String>>[] entregue = new CompletableFuture[1];
		capas.compute(new Chave(consulta, gravar), (chave, atual) -> {
			if (atual != null && (!atual.isDone() || gravar)) {
				entregue[0] = atual;
				// Concluída é entregue uma única vez (a página para de consultar ao recebê-la); a visita seguinte
				// busca de novo. Sem isso, cada consulta da página iniciaria uma nova busca e nunca terminaria.
				return atual.isDone() ? null : atual;
			}
			entregue[0] = CompletableFuture.supplyAsync(() -> {
				Optional<String> capa = buscar(consulta);
				if (gravar && id != null) {
					capa.ifPresent(url -> livroService.salvarImagem(id, url));
				}
				return capa;
			}, executor);
			return entregue[0];
		});
		return entregue[0];
	}

	@PreDestroy
	void encerrar() {
		executor.shutdownNow();
	}

	private Consulta montarConsulta(Livro livro) {
		if (livro == null || livro.getTitulo() == null || livro.getTitulo().isBlank()) {
			throw new IllegalArgumentException("O livro precisa ter um título");
		}

		List<String> autores = livro.getAutores().stream()
				.map(autor -> autor.getNomeAutor())
				.toList();
		String isbn = livro.getIsbn() == null ? "" : livro.getIsbn().replaceAll("[^0-9Xx]", "");
		return new Consulta(livro.getTitulo().strip(), autores, isbn);
	}

	private Optional<String> buscar(Consulta consulta) {
		Optional<String> capa;
		try {
			capa = buscarPeloMcp(consulta);
		} catch (IllegalStateException e) {
			// O servidor MCP depende do Node na máquina; sem ele, consultam-se as fontes diretamente
			capa = Optional.empty();
		}
		if (capa.isEmpty()) {
			capa = buscarNoOpenLibrary(consulta);
		}
		return capa.isPresent() ? capa : buscarDiretoNoArchive(consulta);
	}

	private Optional<String> buscarPeloMcp(Consulta consulta) {
		Map<String, Object> resposta = clienteMcpBooks.chamarFerramenta("search_items",
				Map.of("query", consulta.textoLivre(), "sources", List.of(FONTE), "limit", 10));

		if (!(resposta.get("rows") instanceof List<?> linhas)) {
			return Optional.empty();
		}
		return primeiraCapaReal(linhas.stream()
				.filter(Map.class::isInstance)
				.map(linha -> (Map<?, ?>) linha)
				.filter(linha -> linha.get("source") == null || FONTE.equals(linha.get("source")))
				.filter(linha -> tituloConfere(consulta.titulo(), linha.get("title")))
				.map(linha -> linha.get("identifier")));
	}

	// O Open Library tem capas de edições comerciais; o cover_i só existe quando há capa de verdade
	private Optional<String> buscarNoOpenLibrary(Consulta consulta) {
		try {
			if (consulta.isbn().length() == 10 || consulta.isbn().length() == 13) {
				Optional<String> porIsbn = capaDoOpenLibrary(
						URL_OPEN_LIBRARY + "?isbn={isbn}&fields=title,cover_i&limit=5", null, consulta.isbn());
				if (porIsbn.isPresent()) {
					return porIsbn;
				}
			}
			String titulo = consulta.titulo().split("[:–—]")[0].strip();
			if (consulta.autores().isEmpty()) {
				return capaDoOpenLibrary(URL_OPEN_LIBRARY + "?title={titulo}&fields=title,cover_i&limit=10",
						consulta.titulo(), titulo);
			}
			return capaDoOpenLibrary(
					URL_OPEN_LIBRARY + "?title={titulo}&author={autor}&fields=title,cover_i&limit=10",
					consulta.titulo(), titulo, String.join(" ", consulta.autores()));
		} catch (RestClientException e) {
			// Sem o Open Library, ainda resta o Internet Archive
			return Optional.empty();
		}
	}

	// Com tituloLivro nulo (busca por ISBN) não se confere o título: o ISBN já identifica o livro
	private Optional<String> capaDoOpenLibrary(String url, String tituloLivro, Object... parametros) {
		Map<?, ?> resposta = http.get()
				.uri(url, parametros)
				.header(HttpHeaders.USER_AGENT, USER_AGENT)
				.retrieve()
				.body(Map.class);
		if (resposta == null || !(resposta.get("docs") instanceof List<?> documentos)) {
			return Optional.empty();
		}
		return documentos.stream()
				.filter(Map.class::isInstance)
				.map(documento -> (Map<?, ?>) documento)
				.filter(documento -> tituloLivro == null || tituloConfere(tituloLivro, documento.get("title")))
				.map(documento -> documento.get("cover_i"))
				.filter(Number.class::isInstance)
				.map(id -> URL_CAPA_OPEN_LIBRARY + ((Number) id).longValue() + "-L.jpg")
				.findFirst();
	}

	private Optional<String> buscarDiretoNoArchive(Consulta consulta) {
		String titulo = palavras(consulta.titulo().split("[:–—]")[0]);
		if (titulo.isEmpty()) {
			return Optional.empty();
		}

		if (!consulta.isbn().isEmpty()) {
			Optional<String> porIsbn = pesquisarNoArchive("isbn:(" + consulta.isbn() + ")", consulta.titulo(), false);
			if (porIsbn.isPresent()) {
				return porIsbn;
			}
		}

		String criterioTitulo = "title:(\"" + titulo + "\")";
		String autores = palavras(String.join(" ", consulta.autores()));
		if (!autores.isEmpty()) {
			String criterioAutor = "creator:(" + String.join(" AND ", autores.split(" ")) + ")";
			Optional<String> porAutor = pesquisarNoArchive(criterioTitulo + " AND " + criterioAutor,
					consulta.titulo(), true);
			if (porAutor.isPresent()) {
				return porAutor;
			}
		}
		return pesquisarNoArchive(criterioTitulo, consulta.titulo(), true);
	}

	// A busca do Archive é aproximada: só se aceita um resultado cujo título confere com o do livro
	private Optional<String> pesquisarNoArchive(String criterio, String titulo, boolean exigirTitulo) {
		Map<?, ?> resposta;
		try {
			resposta = http.get()
					.uri(URL_ARCHIVE + "/advancedsearch.php?q={q}&fl={fl}&rows=10&output=json",
							criterio + " AND mediatype:texts", "identifier,title")
					.retrieve()
					.body(Map.class);
		} catch (RestClientException e) {
			throw new IllegalStateException("Falha ao buscar a capa no Internet Archive: " + e.getMessage(), e);
		}

		if (resposta == null || !(resposta.get("response") instanceof Map<?, ?> corpo)
				|| !(corpo.get("docs") instanceof List<?> documentos)) {
			return Optional.empty();
		}
		return primeiraCapaReal(documentos.stream()
				.filter(Map.class::isInstance)
				.map(documento -> (Map<?, ?>) documento)
				.filter(documento -> !exigirTitulo || tituloConfere(titulo, documento.get("title")))
				.map(documento -> documento.get("identifier")));
	}

	private Optional<String> primeiraCapaReal(Stream<?> identificadores) {
		return identificadores
				.filter(String.class::isInstance)
				.map(identificador -> (String) identificador)
				.filter(identificador -> !identificador.isBlank())
				.limit(MAXIMO_CANDIDATOS)
				.map(this::urlDaCapa)
				.filter(this::capaReal)
				.findFirst();
	}

	// Para itens sem capa o Archive devolve um ícone genérico pequeno (cerca de 1,4 KB) em vez de um erro
	private boolean capaReal(String url) {
		try {
			ResponseEntity<byte[]> imagem = http.get().uri(URI.create(url)).retrieve().toEntity(byte[].class);
			if (imagem.getStatusCode().is3xxRedirection()) {
				return true;
			}
			return imagem.getStatusCode().is2xxSuccessful() && imagem.getBody() != null
					&& imagem.getBody().length >= TAMANHO_MINIMO_CAPA;
		} catch (RestClientException e) {
			return false;
		}
	}

	// O Archive pode devolver o título como texto ou como lista de textos
	private boolean tituloConfere(String tituloLivro, Object tituloEncontrado) {
		String esperado = palavras(tituloLivro.split("[:–—]")[0]);
		if (esperado.isEmpty()) {
			return false;
		}
		List<?> candidatos = tituloEncontrado instanceof List<?> lista ? lista : List.of(String.valueOf(tituloEncontrado));
		// O título encontrado deve começar com o do livro (aceita subtítulo, rejeita outras obras que só o citam)
		return candidatos.stream()
				.map(candidato -> palavras(String.valueOf(candidato)) + " ")
				.anyMatch(candidato -> candidato.startsWith(esperado + " "));
	}

	// Minúsculas, sem acentos nem pontuação, com espaços simples
	private String palavras(String texto) {
		return Normalizer.normalize(texto, Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^\\p{L}\\p{N}]+", " ")
				.strip();
	}

	private String urlDaCapa(String identificador) {
		return URL_CAPA + URLEncoder.encode(identificador, StandardCharsets.UTF_8);
	}
}
