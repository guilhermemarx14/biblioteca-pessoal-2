package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import com.guilhermemarx14.biblioteca_pessoal_2.client.ClienteMcpBooks;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

class ObterCapaLivroUseCaseTest {

	private static final String ARCHIVE_BUSCA = "https://archive.org/advancedsearch.php";
	private static final String OPEN_LIBRARY_BUSCA = "https://openlibrary.org/search.json";
	private static final int CAPA_REAL = 5000;
	private static final int ICONE_GENERICO = 1376;

	private ClienteMcpBooks cliente;
	private LivroService livroService;
	private MockRestServiceServer servidor;
	private ObterCapaLivroUseCase useCase;

	@BeforeEach
	void setUp() {
		cliente = mock(ClienteMcpBooks.class);
		livroService = mock(LivroService.class);
		RestClient.Builder builder = RestClient.builder();
		// As fontes são consultadas em sequência e cada candidato tem a imagem verificada: a ordem entre URLs
		// diferentes não importa aos testes
		servidor = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
		useCase = new ObterCapaLivroUseCase(cliente, livroService, builder);
	}

	private static Livro livro(String titulo, String... autores) {
		Livro livro = new Livro();
		livro.setTitulo(titulo);
		for (String autor : autores) {
			livro.getAutores().add(new Autor(autor));
		}
		return livro;
	}

	private void mcpDevolve(Map<?, ?>... linhas) {
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows", List.of(linhas)));
	}

	private static Map<String, String> registro(String identificador, String titulo) {
		return Map.of("source", "archive", "identifier", identificador, "title", titulo);
	}

	private void imagemDoArchive(String identificador, int tamanho) {
		servidor.expect(ExpectedCount.manyTimes(), requestTo("https://archive.org/services/img/" + identificador))
				.andRespond(withSuccess(new byte[tamanho], MediaType.IMAGE_JPEG));
	}

	private void openLibraryDevolve(String json) {
		servidor.expect(ExpectedCount.manyTimes(), requestTo(startsWith(OPEN_LIBRARY_BUSCA)))
				.andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
	}

	private static RequestMatcher consulta(String trecho) {
		return requisicao -> assertThat(requisicao.getURI().getQuery()).contains(trecho);
	}

	@Test
	void usaImagemJaGravadaNoLivroSemBuscar() throws Exception {
		Livro livro = livro("Dom Casmurro");
		livro.setId(1L);
		livro.setImagem("https://archive.org/services/img/gravada");

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/gravada");
		verifyNoInteractions(cliente);
	}

	@Test
	void buscarEmSegundoPlanoNaoGravaNoLivro() throws Exception {
		Livro livro = livro("Dom Casmurro");
		livro.setId(7L);
		mcpDevolve(registro("abc", "Dom Casmurro"));
		imagemDoArchive("abc", CAPA_REAL);

		assertThat(useCase.buscarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verifyNoInteractions(livroService);
	}

	@Test
	void gravaNoLivroAImagemEncontradaEmSegundoPlano() throws Exception {
		Livro livro = livro("Dom Casmurro");
		livro.setId(7L);
		mcpDevolve(registro("abc", "Dom Casmurro"));
		imagemDoArchive("abc", CAPA_REAL);

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verify(livroService).salvarImagem(7L, "https://archive.org/services/img/abc");
	}

	@Test
	void usaMcpEEscolheOPrimeiroRegistroCujoTituloConfere() {
		mcpDevolve(registro("outra-obra", "Retired dreams: Dom Casmurro, myth and modernity"),
				Map.of("source", "loc", "identifier", "de-outra-fonte", "title", "Dom Casmurro"),
				registro("domcasmurro0000mach", "Dom Casmurro : a novel"), registro("outro", "Dom Casmurro"));
		imagemDoArchive("domcasmurro0000mach", CAPA_REAL);

		assertThat(useCase.executar(livro("  Dom Casmurro ", "Machado de Assis")))
				.contains("https://archive.org/services/img/domcasmurro0000mach");
		verify(cliente).chamarFerramenta("search_items",
				Map.of("query", "Dom Casmurro Machado de Assis", "sources", List.of("archive"), "limit", 10));
	}

	@Test
	void descartaOIconeGenericoDoArchiveEUsaOProximoCandidato() {
		mcpDevolve(registro("sem-capa", "Dom Casmurro"), registro("com-capa", "Dom Casmurro"));
		imagemDoArchive("sem-capa", ICONE_GENERICO);
		imagemDoArchive("com-capa", CAPA_REAL);

		assertThat(useCase.executar(livro("Dom Casmurro"))).contains("https://archive.org/services/img/com-capa");
	}

	@Test
	void usaOOpenLibraryQuandoOArchiveSoTemOIconeGenerico() {
		mcpDevolve(registro("sem-capa", "Dom Casmurro"));
		imagemDoArchive("sem-capa", ICONE_GENERICO);
		servidor.expect(requestTo(startsWith(OPEN_LIBRARY_BUSCA)))
				.andExpect(consulta("title=Dom Casmurro"))
				.andExpect(consulta("author=Machado de Assis"))
				.andRespond(withSuccess("{\"docs\":[{\"title\":\"Dom Casmurro\"},{\"title\":\"Dom Casmurro\",\"cover_i\":647501}]}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro("Dom Casmurro", "Machado de Assis")))
				.contains("https://covers.openlibrary.org/b/id/647501-L.jpg");
		servidor.verify();
	}

	@Test
	void usaOIsbnNoOpenLibrarySemExigirQueOTituloConfira() {
		Livro livro = livro("Dom Casmurro");
		livro.setIsbn("978-85-359-0277-1");
		mcpDevolve();
		servidor.expect(requestTo(startsWith(OPEN_LIBRARY_BUSCA)))
				.andExpect(consulta("isbn=9788535902771"))
				.andRespond(withSuccess("{\"docs\":[{\"title\":\"Titulo da edicao\",\"cover_i\":42}]}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro)).contains("https://covers.openlibrary.org/b/id/42-L.jpg");
		servidor.verify();
	}

	@Test
	void consultaOArchivePorTituloEAutorQuandoServidorMcpNaoPodeSerExecutado() {
		when(cliente.chamarFerramenta(eq("search_items"), anyMap()))
				.thenThrow(new IllegalStateException("Não foi possível iniciar o servidor MCP Books"));
		openLibraryDevolve("{\"docs\":[]}");
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA)))
				.andExpect(method(HttpMethod.GET))
				.andExpect(consulta("title:(\"dom casmurro\") AND creator:(machado AND de AND assis)"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"domcasmurro0000mach\",\"title\":\"Dom Casmurro\"}]}}",
						MediaType.APPLICATION_JSON));
		imagemDoArchive("domcasmurro0000mach", CAPA_REAL);

		assertThat(useCase.executar(livro("Dom Casmurro: edição comentada", "Machado de Assis")))
				.contains("https://archive.org/services/img/domcasmurro0000mach");
		servidor.verify();
	}

	@Test
	void tentaSoPeloTituloNoArchiveQuandoAutorNaoRetornaNada() {
		mcpDevolve();
		openLibraryDevolve("{\"docs\":[]}");
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA))).andExpect(consulta("creator:(machado AND de AND assis)"))
				.andRespond(withSuccess("{\"response\":{\"docs\":[]}}", MediaType.APPLICATION_JSON));
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA)))
				.andExpect(consulta("title:(\"dom casmurro\") AND mediatype:texts"))
				.andRespond(withSuccess("{\"response\":{\"docs\":[{\"identifier\":\"abc\",\"title\":\"Dom Casmurro\"}]}}",
						MediaType.APPLICATION_JSON));
		imagemDoArchive("abc", CAPA_REAL);

		assertThat(useCase.executar(livro("Dom Casmurro", "Machado de Assis")))
				.contains("https://archive.org/services/img/abc");
		servidor.verify();
	}

	@Test
	void openLibraryForaDoArNaoImpedeABuscaNoArchive() {
		mcpDevolve();
		servidor.expect(requestTo(startsWith(OPEN_LIBRARY_BUSCA))).andRespond(withServerError());
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA)))
				.andRespond(withSuccess("{\"response\":{\"docs\":[{\"identifier\":\"abc\",\"title\":\"Dom Casmurro\"}]}}",
						MediaType.APPLICATION_JSON));
		imagemDoArchive("abc", CAPA_REAL);

		assertThat(useCase.executar(livro("Dom Casmurro"))).contains("https://archive.org/services/img/abc");
	}

	@Test
	void naoRetornaCapaDeOutroLivroCujoTituloApenasCitaOBuscado() {
		mcpDevolve();
		openLibraryDevolve("{\"docs\":[{\"title\":\"Retired dreams: Dom Casmurro, myth and modernity\",\"cover_i\":9}]}");
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA))).andExpect(consulta("title:(\"dom casmurro\")"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"outra-obra\",\"title\":\"Retired dreams : Dom Casmurro, myth and modernity\"}]}}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro("Dom Casmurro"))).isEmpty();
		servidor.verify();
	}

	@Test
	void naoRepeteBuscaEmAndamentoETentaDeNovoDepoisDeFalha() throws Exception {
		Livro livro = livro("Dom Casmurro");
		CountDownLatch liberar = new CountDownLatch(1);
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenAnswer(chamada -> {
			liberar.await();
			throw new IllegalStateException("falha");
		}).thenReturn(Map.of("rows", List.of(registro("abc", "Dom Casmurro"))));
		openLibraryDevolve("{\"docs\":[]}");
		servidor.expect(requestTo(startsWith(ARCHIVE_BUSCA))).andRespond(withServerError());
		imagemDoArchive("abc", CAPA_REAL);

		CompletableFuture<Optional<String>> emAndamento = useCase.executarEmSegundoPlano(livro);
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(emAndamento);
		liberar.countDown();
		assertThatThrownBy(() -> emAndamento.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);

		// A falha é entregue uma vez à página; só a consulta seguinte busca de novo
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(emAndamento);
		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verify(cliente, times(2)).chamarFerramenta(eq("search_items"), anyMap());
	}

	@Test
	void entregaUmaVezOResultadoVazioEmVezDeBuscarSemParar() throws Exception {
		Livro livro = livro("Livro Sem Capa");
		mcpDevolve();
		openLibraryDevolve("{\"docs\":[]}");
		servidor.expect(ExpectedCount.manyTimes(), requestTo(startsWith(ARCHIVE_BUSCA)))
				.andRespond(withSuccess("{\"response\":{\"docs\":[]}}", MediaType.APPLICATION_JSON));

		CompletableFuture<Optional<String>> busca = useCase.executarEmSegundoPlano(livro);
		assertThat(busca.get(5, TimeUnit.SECONDS)).isEmpty();

		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(busca);
		verify(cliente, times(1)).chamarFerramenta(eq("search_items"), anyMap());
	}

	@Test
	void lancaErroQuandoLivroSemTitulo() {
		assertThatThrownBy(() -> useCase.executar(new Livro())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.executar(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.executarEmSegundoPlano(new Livro()))
				.isInstanceOf(IllegalArgumentException.class);
		verifyNoInteractions(cliente);
	}
}