package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.guilhermemarx14.biblioteca_pessoal_2.client.ClienteMcpBooks;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

import jakarta.annotation.PreDestroy;

/**
 * Obtém a URL da imagem da capa de um livro pelo servidor MCP Books. O servidor devolve registros do Internet
 * Archive, cujo identificador dá acesso à imagem de capa em /services/img. Se o servidor MCP não puder ser executado
 * ou não achar nada, a busca é feita diretamente na API do Internet Archive.
 */
@Component
public class ObterCapaLivroUseCase {

	private static final String FONTE = "archive";
	private static final String URL_ARCHIVE = "https://archive.org";
	private static final String URL_CAPA = URL_ARCHIVE + "/services/img/";

	private final ClienteMcpBooks clienteMcpBooks;
	private final LivroService livroService;
	private final RestClient archive;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	// Busca mais recente de cada consulta: enquanto em andamento é reaproveitada; depois de concluída, é substituída
	private final Map<Chave, CompletableFuture<Optional<String>>> capas = new ConcurrentHashMap<>();

	@Autowired
	public ObterCapaLivroUseCase(ClienteMcpBooks clienteMcpBooks, LivroService livroService) {
		this(clienteMcpBooks, livroService, RestClient.builder());
	}

	ObterCapaLivroUseCase(ClienteMcpBooks clienteMcpBooks, LivroService livroService,
			RestClient.Builder restClientBuilder) {
		this.clienteMcpBooks = clienteMcpBooks;
		this.livroService = livroService;
		this.archive = restClientBuilder.baseUrl(URL_ARCHIVE).build();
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
		return capas.compute(new Chave(consulta, gravar), (chave, atual) -> atual != null && !atual.isDone() ? atual
				: CompletableFuture.supplyAsync(() -> {
					Optional<String> capa = buscar(consulta);
					if (gravar && id != null) {
						capa.ifPresent(url -> livroService.salvarImagem(id, url));
					}
					return capa;
				}, executor));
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
			// O servidor MCP depende do Node na máquina; sem ele, consulta-se a mesma fonte diretamente
			capa = Optional.empty();
		}
		return capa.isPresent() ? capa : buscarDiretoNoArchive(consulta);
	}

	private Optional<String> buscarPeloMcp(Consulta consulta) {
		Map<String, Object> resposta = clienteMcpBooks.chamarFerramenta("search_items",
				Map.of("query", consulta.textoLivre(), "sources", List.of(FONTE), "limit", 10));

		if (!(resposta.get("rows") instanceof List<?> linhas)) {
			return Optional.empty();
		}
		return linhas.stream()
				.filter(Map.class::isInstance)
				.map(linha -> (Map<?, ?>) linha)
				.filter(linha -> linha.get("source") == null || FONTE.equals(linha.get("source")))
				.filter(linha -> tituloConfere(consulta.titulo(), linha.get("title")))
				.map(linha -> linha.get("identifier"))
				.filter(String.class::isInstance)
				.map(identificador -> (String) identificador)
				.filter(identificador -> !identificador.isBlank())
				.findFirst()
				.map(this::urlDaCapa);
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
			resposta = archive.get()
					.uri("/advancedsearch.php?q={q}&fl={fl}&rows=10&output=json", criterio + " AND mediatype:texts",
							"identifier,title")
					.retrieve()
					.body(Map.class);
		} catch (RestClientException e) {
			throw new IllegalStateException("Falha ao buscar a capa no Internet Archive: " + e.getMessage(), e);
		}

		if (resposta == null || !(resposta.get("response") instanceof Map<?, ?> corpo)
				|| !(corpo.get("docs") instanceof List<?> documentos)) {
			return Optional.empty();
		}
		return documentos.stream()
				.filter(Map.class::isInstance)
				.map(documento -> (Map<?, ?>) documento)
				.filter(documento -> !exigirTitulo || tituloConfere(titulo, documento.get("title")))
				.map(documento -> documento.get("identifier"))
				.filter(String.class::isInstance)
				.map(identificador -> (String) identificador)
				.filter(identificador -> !identificador.isBlank())
				.findFirst()
				.map(this::urlDaCapa);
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
