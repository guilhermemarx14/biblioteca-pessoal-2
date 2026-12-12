package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import com.guilhermemarx14.biblioteca_pessoal_2.client.ClienteMcpBooks;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

class ObterCapaLivroUseCaseTest {

	private ClienteMcpBooks cliente;
	private LivroService livroService;
	private MockRestServiceServer servidor;
	private ObterCapaLivroUseCase useCase;

	@BeforeEach
	void setUp() {
		cliente = mock(ClienteMcpBooks.class);
		livroService = mock(LivroService.class);
		RestClient.Builder builder = RestClient.builder();
		servidor = MockRestServiceServer.bindTo(builder).build();
		useCase = new ObterCapaLivroUseCase(cliente, livroService, builder);
	}

	@Test
	void usaImagemJaGravadaNoLivroSemBuscar() throws Exception {
		Livro livro = new Livro();
		livro.setId(1L);
		livro.setTitulo("Dom Casmurro");
		livro.setImagem("https://archive.org/services/img/gravada");

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/gravada");
		verifyNoInteractions(cliente);
	}

	@Test
	void buscarEmSegundoPlanoNaoGravaNoLivro() throws Exception {
		Livro livro = new Livro();
		livro.setId(7L);
		livro.setTitulo("Dom Casmurro");
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows",
				List.of(Map.of("source", "archive", "identifier", "abc", "title", "Dom Casmurro"))));

		assertThat(useCase.buscarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verifyNoInteractions(livroService);
	}

	@Test
	void gravaNoLivroAImagemEncontradaEmSegundoPlano() throws Exception {
		Livro livro = new Livro();
		livro.setId(7L);
		livro.setTitulo("Dom Casmurro");
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows",
				List.of(Map.of("source", "archive", "identifier", "abc", "title", "Dom Casmurro"))));

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verify(livroService).salvarImagem(7L, "https://archive.org/services/img/abc");
	}

	@Test
	void usaMcpEEscolheOPrimeiroRegistroCujoTituloConfere() {
		Livro livro = new Livro();
		livro.setTitulo("  Dom Casmurro ");
		livro.getAutores().add(new Autor("Machado de Assis"));
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows",
				List.of(Map.of("source", "archive", "identifier", "outra-obra", "title",
						"Retired dreams: Dom Casmurro, myth and modernity"),
						Map.of("source", "loc", "identifier", "de-outra-fonte", "title", "Dom Casmurro"),
						Map.of("source", "archive", "identifier", "domcasmurro0000mach", "title", "Dom Casmurro : a novel"),
						Map.of("source", "archive", "identifier", "outro", "title", "Dom Casmurro"))));

		var capa = useCase.executar(livro);

		assertThat(capa).contains("https://archive.org/services/img/domcasmurro0000mach");
		verify(cliente).chamarFerramenta("search_items",
				Map.of("query", "Dom Casmurro Machado de Assis", "sources", List.of("archive"), "limit", 10));
	}

	@Test
	void consultaOArchivePorTituloEAutorQuandoServidorMcpNaoPodeSerExecutado() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro: edição comentada");
		livro.getAutores().add(new Autor("Machado de Assis"));
		when(cliente.chamarFerramenta(eq("search_items"), anyMap()))
				.thenThrow(new IllegalStateException("Não foi possível iniciar o servidor MCP Books"));
		servidor.expect(requestTo(containsString("https://archive.org/advancedsearch.php?q=")))
				.andExpect(method(HttpMethod.GET))
				.andExpect(consulta("title:(\"dom casmurro\") AND creator:(machado AND de AND assis)"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"domcasmurro0000mach\",\"title\":\"Dom Casmurro\"}]}}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro)).contains("https://archive.org/services/img/domcasmurro0000mach");
		servidor.verify();
	}

	@Test
	void usaOIsbnQuandoInformado() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		livro.setIsbn("978-85-359-0277-1");
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows", List.of()));
		servidor.expect(consulta("isbn:(9788535902771)"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"edicao-pelo-isbn\",\"title\":\"Titulo diferente\"}]}}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro)).contains("https://archive.org/services/img/edicao-pelo-isbn");
		servidor.verify();
	}

	@Test
	void tentaSoPeloTituloQuandoAutorNaoRetornaNada() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		livro.getAutores().add(new Autor("Machado de Assis"));
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows", List.of()));
		servidor.expect(consulta("creator:(machado AND de AND assis)"))
				.andRespond(withSuccess("{\"response\":{\"docs\":[]}}", MediaType.APPLICATION_JSON));
		servidor.expect(consulta("title:(\"dom casmurro\") AND mediatype:texts"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"abc\",\"title\":\"Dom Casmurro\"}]}}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro)).contains("https://archive.org/services/img/abc");
		servidor.verify();
	}

	@Test
	void naoRetornaCapaDeOutroLivroCujoTituloApenasCitaOBuscado() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenReturn(Map.of("rows", List.of()));
		servidor.expect(consulta("title:(\"dom casmurro\")"))
				.andRespond(withSuccess(
						"{\"response\":{\"docs\":[{\"identifier\":\"outra-obra\",\"title\":\"Retired dreams : Dom Casmurro, myth and modernity\"}]}}",
						MediaType.APPLICATION_JSON));

		assertThat(useCase.executar(livro)).isEmpty();
		servidor.verify();
	}

	@Test
	void naoRepeteBuscaEmAndamentoETentaDeNovoDepoisDeFalha() throws Exception {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		CountDownLatch liberar = new CountDownLatch(1);
		when(cliente.chamarFerramenta(eq("search_items"), anyMap())).thenAnswer(chamada -> {
			liberar.await();
			throw new IllegalStateException("falha");
		}).thenReturn(Map.of("rows", List.of(Map.of("source", "archive", "identifier", "abc", "title", "Dom Casmurro"))));
		servidor.expect(requestTo(containsString("https://archive.org/advancedsearch.php")))
				.andRespond(withServerError());

		CompletableFuture<Optional<String>> emAndamento = useCase.executarEmSegundoPlano(livro);
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(emAndamento);
		liberar.countDown();
		assertThatThrownBy(() -> emAndamento.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS))
				.contains("https://archive.org/services/img/abc");
		verify(cliente, times(2)).chamarFerramenta(eq("search_items"), anyMap());
	}

	private static RequestMatcher consulta(String trecho) {
		return requisicao -> assertThat(requisicao.getURI().getQuery()).contains(trecho);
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
