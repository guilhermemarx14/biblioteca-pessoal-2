package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.service.AutorService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase.Obtidas;

class AutorControllerTest {

	private AutorService autorService;
	private PreencherHistoriaAutoresUseCase preencherHistoria;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		autorService = mock(AutorService.class);
		preencherHistoria = mock(PreencherHistoriaAutoresUseCase.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new AutorController(autorService, preencherHistoria)).build();
		when(autorService.validarNome("Machado de Assis")).thenReturn("Machado de Assis");
		when(autorService.validarAtualizacao(1L, "Machado de Assis")).thenReturn("Machado de Assis");
	}

	private static Autor machado() {
		Autor autor = new Autor("Machado de Assis");
		autor.setId(1L);
		return autor;
	}

	private void historiaObtida(Obtidas obtidas) {
		when(preencherHistoria.iniciar(List.of("Machado de Assis"))).thenReturn(() -> obtidas);
	}

	@Test
	void cadastrarBuscaAHistoriaAntesDeGravarOAutor() throws Exception {
		Obtidas obtidas = new Obtidas(Map.of("machado de assis", "Nasceu no Rio."), List.of());
		historiaObtida(obtidas);
		Autor autor = machado();
		when(autorService.cadastrar("Machado de Assis")).thenReturn(autor);

		mockMvc.perform(post("/autores").param("nomeAutor", "Machado de Assis")).andExpect(redirectedUrl("/autores"))
				.andExpect(flash().attribute("sucesso", "Autor cadastrado")).andExpect(flash().attributeCount(1));

		InOrder ordem = inOrder(preencherHistoria, autorService);
		ordem.verify(preencherHistoria).iniciar(List.of("Machado de Assis"));
		ordem.verify(autorService).cadastrar("Machado de Assis");
		ordem.verify(preencherHistoria).gravar(List.of(autor), obtidas.historias());
	}

	@Test
	void atualizarBuscaAHistoriaAntesDeGravarAAlteracao() throws Exception {
		Obtidas obtidas = new Obtidas(Map.of("machado de assis", "Nasceu no Rio."), List.of());
		historiaObtida(obtidas);
		Autor autor = machado();
		when(autorService.atualizar(1L, "Machado de Assis")).thenReturn(autor);

		mockMvc.perform(post("/autores/1").param("nomeAutor", "Machado de Assis"))
				.andExpect(redirectedUrl("/autores")).andExpect(flash().attribute("sucesso", "Autor atualizado"));

		InOrder ordem = inOrder(preencherHistoria, autorService);
		ordem.verify(autorService).validarAtualizacao(1L, "Machado de Assis");
		ordem.verify(preencherHistoria).iniciar(List.of("Machado de Assis"));
		ordem.verify(autorService).atualizar(1L, "Machado de Assis");
		ordem.verify(preencherHistoria).gravar(List.of(autor), obtidas.historias());
	}

	@Test
	void salvaOAutorEAvisaQuandoABuscaDaHistoriaFalha() throws Exception {
		historiaObtida(new Obtidas(Map.of(), List.of("a história de Machado de Assis (Gemini fora do ar)")));
		when(autorService.cadastrar("Machado de Assis")).thenReturn(machado());

		mockMvc.perform(post("/autores").param("nomeAutor", "Machado de Assis")).andExpect(redirectedUrl("/autores"))
				.andExpect(flash().attribute("sucesso", "Autor cadastrado"))
				.andExpect(flash().attribute("aviso", Matchers.containsString("Gemini fora do ar")));
	}

	@Test
	void naoBuscaHistoriaQuandoONomeEInvalido() throws Exception {
		doThrow(new IllegalArgumentException("O nome do autor é obrigatório")).when(autorService).validarNome(" ");

		mockMvc.perform(post("/autores").param("nomeAutor", " ")).andExpect(redirectedUrl("/autores"))
				.andExpect(flash().attribute("erro", "O nome do autor é obrigatório"));

		verifyNoInteractions(preencherHistoria);
		verify(autorService, never()).cadastrar(" ");
	}

	@Test
	void naoBuscaHistoriaQuandoAAtualizacaoEInvalida() throws Exception {
		doThrow(new IllegalArgumentException("Já existe um autor com o nome: X")).when(autorService)
				.validarAtualizacao(1L, "X");

		mockMvc.perform(post("/autores/1").param("nomeAutor", "X")).andExpect(redirectedUrl("/autores"))
				.andExpect(flash().attribute("erro", "Já existe um autor com o nome: X"));

		verifyNoInteractions(preencherHistoria);
	}

	@Test
	void detalharMostraNomeEHistoriaDoAutor() throws Exception {
		Autor autor = machado();
		when(autorService.buscar(1L)).thenReturn(autor);
		when(autorService.buscarHistoria(1L)).thenReturn(Optional.of("Nasceu no Rio de Janeiro."));

		mockMvc.perform(get("/autores/1")).andExpect(status().isOk()).andExpect(view().name("autores/detalhe"))
				.andExpect(model().attribute("autor", autor))
				.andExpect(model().attribute("historia", "Nasceu no Rio de Janeiro."));
	}

	@Test
	void detalharSemHistoriaAindaMostraAPagina() throws Exception {
		when(autorService.buscar(1L)).thenReturn(machado());
		when(autorService.buscarHistoria(1L)).thenReturn(Optional.empty());

		mockMvc.perform(get("/autores/1")).andExpect(view().name("autores/detalhe"))
				.andExpect(model().attribute("historia", Matchers.nullValue()));
	}

	@Test
	void detalharRedirecionaQuandoAutorNaoExiste() throws Exception {
		when(autorService.buscar(9L)).thenThrow(new NoSuchElementException("Autor não encontrado: 9"));

		mockMvc.perform(get("/autores/9")).andExpect(redirectedUrl("/autores"))
				.andExpect(flash().attribute("erro", "Autor não encontrado: 9"));
	}
}