package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterCapaLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterSumarioLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase;

class LivroControllerDetalheTest {

	private LivroService livroService;
	private ObterSumarioLivroUseCase obterSumario;
	private ObterCapaLivroUseCase obterCapa;
	private PreencherHistoriaAutoresUseCase preencherHistoria;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		livroService = mock(LivroService.class);
		obterSumario = mock(ObterSumarioLivroUseCase.class);
		obterCapa = mock(ObterCapaLivroUseCase.class);
		preencherHistoria = mock(PreencherHistoriaAutoresUseCase.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new LivroController(livroService, obterSumario, obterCapa,
				mock(ObterComplementosLivroUseCase.class), preencherHistoria)).build();
	}

	@Test
	void capaRetornaUrlQuandoPronta() throws Exception {
		Livro livro = new Livro();
		when(livroService.buscar(1L)).thenReturn(livro);
		when(obterCapa.executarEmSegundoPlano(livro))
				.thenReturn(CompletableFuture.completedFuture(Optional.of("https://archive.org/services/img/abc")));

		mockMvc.perform(get("/livros/1/capa")).andExpect(status().isOk())
				.andExpect(content().string("https://archive.org/services/img/abc"));
	}

	@Test
	void capaRetornaAcceptedEnquantoBuscaNaoTermina() throws Exception {
		when(livroService.buscar(1L)).thenReturn(new Livro());
		when(obterCapa.executarEmSegundoPlano(any())).thenReturn(new CompletableFuture<>());

		mockMvc.perform(get("/livros/1/capa")).andExpect(status().isAccepted());
	}

	@Test
	void capaRetornaSemConteudoQuandoNaoEncontrada() throws Exception {
		when(livroService.buscar(1L)).thenReturn(new Livro());
		when(obterCapa.executarEmSegundoPlano(any()))
				.thenReturn(CompletableFuture.completedFuture(Optional.empty()));

		mockMvc.perform(get("/livros/1/capa")).andExpect(status().isNoContent());
	}

	@Test
	void capaRetornaBadGatewayQuandoBuscaFalha() throws Exception {
		when(livroService.buscar(1L)).thenReturn(new Livro());
		when(obterCapa.executarEmSegundoPlano(any()))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Falha no MCP")));

		mockMvc.perform(get("/livros/1/capa")).andExpect(status().isBadGateway())
				.andExpect(content().string("Falha no MCP"));
	}

	@Test
	void detalharMostraTelaDoLivro() throws Exception {
		Livro livro = new Livro();
		when(livroService.buscar(1L)).thenReturn(livro);

		mockMvc.perform(get("/livros/1")).andExpect(status().isOk()).andExpect(view().name("livros/detalhe"));
	}

	@Test
	void detalharRedirecionaQuandoLivroNaoExiste() throws Exception {
		when(livroService.buscar(9L)).thenThrow(new NoSuchElementException("Livro não encontrado: 9"));

		mockMvc.perform(get("/livros/9")).andExpect(redirectedUrl("/livros"));
	}

	@Test
	void sumarioRetornaTextoDoGeminiQuandoPronto() throws Exception {
		Livro livro = new Livro();
		when(livroService.buscar(1L)).thenReturn(livro);
		when(obterSumario.executarEmSegundoPlano(livro)).thenReturn(CompletableFuture.completedFuture("Capítulo 1"));

		mockMvc.perform(get("/livros/1/sumario")).andExpect(status().isOk()).andExpect(content().string("Capítulo 1"));
	}

	@Test
	void sumarioRetornaAcceptedEnquantoGeminiNaoResponde() throws Exception {
		when(livroService.buscar(1L)).thenReturn(new Livro());
		when(obterSumario.executarEmSegundoPlano(any())).thenReturn(new CompletableFuture<>());

		mockMvc.perform(get("/livros/1/sumario")).andExpect(status().isAccepted());
	}

	@Test
	void sumarioRetornaBadGatewayQuandoGeminiFalha() throws Exception {
		when(livroService.buscar(1L)).thenReturn(new Livro());
		when(obterSumario.executarEmSegundoPlano(any()))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Falha ao consultar o Gemini")));

		mockMvc.perform(get("/livros/1/sumario")).andExpect(status().isBadGateway())
				.andExpect(content().string("Falha ao consultar o Gemini"));
	}

	@Test
	void sumarioRetorna404QuandoLivroNaoExiste() throws Exception {
		when(livroService.buscar(9L)).thenThrow(new NoSuchElementException("Livro não encontrado: 9"));

		mockMvc.perform(get("/livros/9/sumario")).andExpect(status().isNotFound());
	}
}
