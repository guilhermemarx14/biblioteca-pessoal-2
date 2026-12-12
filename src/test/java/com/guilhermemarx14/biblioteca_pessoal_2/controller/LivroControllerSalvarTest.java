package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterCapaLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase.Complementos;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterSumarioLivroUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase;

class LivroControllerSalvarTest {

	private LivroService livroService;
	private ObterComplementosLivroUseCase obterComplementos;
	private PreencherHistoriaAutoresUseCase preencherHistoria;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		livroService = mock(LivroService.class);
		obterComplementos = mock(ObterComplementosLivroUseCase.class);
		preencherHistoria = mock(PreencherHistoriaAutoresUseCase.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new LivroController(livroService,
				mock(ObterSumarioLivroUseCase.class), mock(ObterCapaLivroUseCase.class), obterComplementos,
				preencherHistoria)).build();
	}

	private static Complementos completos() {
		return new Complementos("url-da-capa", "sumário", Map.of("machado", "história"), List.of());
	}

	@Test
	void cadastrarBuscaTudoAntesDeGravarEGravaOLivroComImagemESumario() throws Exception {
		Livro rascunho = new Livro();
		Livro salvo = new Livro();
		salvo.setId(1L);
		salvo.getAutores().add(new Autor("Machado"));
		when(livroService.rascunho(eq(null), any(), anyCollection())).thenReturn(rascunho);
		when(obterComplementos.executar(rascunho)).thenReturn(completos());
		when(livroService.cadastrar(any(), anyCollection(), anyCollection())).thenReturn(salvo);

		mockMvc.perform(post("/livros").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/livros"))
				.andExpect(flash().attribute("sucesso", "Livro cadastrado")).andExpect(flash().attributeCount(1));

		InOrder ordem = inOrder(livroService, obterComplementos, preencherHistoria);
		ordem.verify(livroService).validarCadastro(any());
		ordem.verify(obterComplementos).executar(rascunho);
		ArgumentCaptor<Livro> gravado = ArgumentCaptor.forClass(Livro.class);
		ordem.verify(livroService).cadastrar(gravado.capture(), anyCollection(), anyCollection());
		ordem.verify(preencherHistoria).gravar(salvo.getAutores(), Map.of("machado", "história"));
		Livro dados = gravado.getValue();
		assertThat(dados.getImagem()).isEqualTo("url-da-capa");
		assertThat(dados.getSumario()).isEqualTo("sumário");
	}

	@Test
	void atualizarBuscaTudoAntesDeGravar() throws Exception {
		Livro rascunho = new Livro();
		Livro atualizado = new Livro();
		atualizado.setId(1L);
		when(livroService.rascunho(eq(1L), any(), anyCollection())).thenReturn(rascunho);
		when(obterComplementos.executar(rascunho)).thenReturn(completos());
		when(livroService.atualizar(eq(1L), any(), anyCollection(), anyCollection())).thenReturn(atualizado);

		mockMvc.perform(post("/livros/1").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(redirectedUrl("/livros")).andExpect(flash().attribute("sucesso", "Livro atualizado"));

		InOrder ordem = inOrder(livroService, obterComplementos, preencherHistoria);
		ordem.verify(livroService).validarAtualizacao(eq(1L), any());
		ordem.verify(obterComplementos).executar(rascunho);
		ordem.verify(livroService).atualizar(eq(1L), any(), anyCollection(), anyCollection());
		ordem.verify(preencherHistoria).gravar(atualizado.getAutores(), Map.of("machado", "história"));
	}

	@Test
	void salvaOLivroEAvisaComOMotivoQuandoUmaBuscaFalha() throws Exception {
		Livro salvo = new Livro();
		salvo.setId(1L);
		when(obterComplementos.executar(any()))
				.thenReturn(new Complementos("url", null, Map.of(), List.of("o sumário (Gemini fora do ar)")));
		when(livroService.cadastrar(any(), anyCollection(), anyCollection())).thenReturn(salvo);

		mockMvc.perform(post("/livros").param("isbn", "123").param("titulo", "Dom Casmurro"))
				.andExpect(redirectedUrl("/livros")).andExpect(flash().attribute("sucesso", "Livro cadastrado"))
				.andExpect(flash().attribute("aviso", Matchers.containsString("o sumário (Gemini fora do ar)")));
	}

	@Test
	void naoBuscaNemGravaQuandoOLivroEInvalido() throws Exception {
		doThrow(new IllegalArgumentException("O ISBN é obrigatório")).when(livroService)
				.validarCadastro(any());

		mockMvc.perform(post("/livros").param("titulo", "Dom Casmurro")).andExpect(status().isOk());

		verifyNoInteractions(obterComplementos, preencherHistoria);
		verify(livroService, never()).cadastrar(any(), anyCollection(), anyCollection());
	}
}