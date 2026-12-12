package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterCapaLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterSumarioLivroUseCase;

class LivroControllerSalvarTest {

	private LivroService livroService;
	private ObterSumarioLivroUseCase obterSumario;
	private ObterCapaLivroUseCase obterCapa;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		livroService = mock(LivroService.class);
		obterSumario = mock(ObterSumarioLivroUseCase.class);
		obterCapa = mock(ObterCapaLivroUseCase.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new LivroController(livroService, obterSumario, obterCapa)).build();
	}

	@Test
	void cadastrarEsperaAsBuscasEGravaOsResultadosNaPropriaThread() throws Exception {
		Livro salvo = new Livro();
		salvo.setId(1L);
		when(livroService.cadastrar(any(), anyCollection(), anyCollection())).thenReturn(salvo);
		when(obterCapa.buscarEmSegundoPlano(salvo)).thenReturn(CompletableFuture.completedFuture(Optional.of("url")));
		when(obterSumario.buscarEmSegundoPlano(salvo)).thenReturn(CompletableFuture.completedFuture("sumário"));

		mockMvc.perform(post("/livros").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/livros"))
				.andExpect(flash().attribute("sucesso", "Livro cadastrado"))
				.andExpect(flash().attributeCount(1));

		verify(livroService).salvarImagem(1L, "url");
		verify(livroService).salvarSumario(1L, "sumário");
	}

	@Test
	void atualizarBuscaEGravaImagemESumario() throws Exception {
		Livro atualizado = new Livro();
		atualizado.setId(1L);
		when(livroService.atualizar(eq(1L), any(), anyCollection(), anyCollection())).thenReturn(atualizado);
		when(obterCapa.buscarEmSegundoPlano(atualizado))
				.thenReturn(CompletableFuture.completedFuture(Optional.of("url")));
		when(obterSumario.buscarEmSegundoPlano(atualizado)).thenReturn(CompletableFuture.completedFuture("sumário"));

		mockMvc.perform(post("/livros/1").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(redirectedUrl("/livros")).andExpect(flash().attribute("sucesso", "Livro atualizado"));

		verify(livroService).salvarImagem(1L, "url");
		verify(livroService).salvarSumario(1L, "sumário");
	}

	@Test
	void naoGravaDeNovoOQueJaEstavaNoLivro() throws Exception {
		Livro salvo = new Livro();
		salvo.setId(1L);
		salvo.setImagem("url");
		salvo.setSumario("sumário");
		when(livroService.atualizar(eq(1L), any(), anyCollection(), anyCollection())).thenReturn(salvo);
		when(obterCapa.buscarEmSegundoPlano(salvo)).thenReturn(CompletableFuture.completedFuture(Optional.of("url")));
		when(obterSumario.buscarEmSegundoPlano(salvo)).thenReturn(CompletableFuture.completedFuture("sumário"));

		mockMvc.perform(post("/livros/1").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(flash().attribute("sucesso", "Livro atualizado")).andExpect(flash().attributeCount(1));

		verify(livroService, never()).salvarImagem(anyLong(), anyString());
		verify(livroService, never()).salvarSumario(anyLong(), anyString());
	}

	@Test
	void salvaOLivroEAvisaComOMotivoQuandoUmaBuscaFalha() throws Exception {
		Livro salvo = new Livro();
		salvo.setId(1L);
		when(livroService.cadastrar(any(), anyCollection(), anyCollection())).thenReturn(salvo);
		when(obterCapa.buscarEmSegundoPlano(salvo)).thenReturn(CompletableFuture.completedFuture(Optional.empty()));
		when(obterSumario.buscarEmSegundoPlano(salvo))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Gemini fora do ar")));

		mockMvc.perform(post("/livros").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(redirectedUrl("/livros")).andExpect(flash().attribute("sucesso", "Livro cadastrado"))
				.andExpect(flash().attribute("aviso", Matchers.allOf(
						Matchers.containsString("o sumário (Gemini fora do ar)"),
						Matchers.not(Matchers.containsString("a imagem")))));

		verify(livroService, never()).salvarSumario(anyLong(), anyString());
	}

	@Test
	void naoBuscaQuandoOLivroNaoFoiSalvo() throws Exception {
		when(livroService.cadastrar(any(), anyCollection(), anyCollection()))
				.thenThrow(new IllegalArgumentException("O ISBN é obrigatório"));

		mockMvc.perform(post("/livros").param("titulo", "Dom Casmurro")).andExpect(status().isOk());

		verifyNoInteractions(obterCapa, obterSumario);
	}
}
