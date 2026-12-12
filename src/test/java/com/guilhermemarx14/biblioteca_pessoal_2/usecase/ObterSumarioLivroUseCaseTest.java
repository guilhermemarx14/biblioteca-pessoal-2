package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;

class ObterSumarioLivroUseCaseTest {

	private ConsultarGeminiUseCase gemini;
	private ObterSumarioLivroUseCase useCase;

	@BeforeEach
	void setUp() {
		gemini = mock(ConsultarGeminiUseCase.class);
		useCase = new ObterSumarioLivroUseCase(gemini);
	}

	@Test
	void enviaTituloEAutoresAoGeminiERetornaOSumario() {
		Livro livro = new Livro();
		livro.setTitulo("  Dom Casmurro ");
		livro.getAutores().add(new Autor("Machado de Assis"));
		when(gemini.executar(anyString())).thenReturn("Capítulo 1 ...");

		String sumario = useCase.executar(livro);

		assertThat(sumario).isEqualTo("Capítulo 1 ...");
		verify(gemini).executar(
				"Escreva em português um sumário do livro \"Dom Casmurro\" de Machado de Assis. Responda apenas com o sumário.");
	}

	@Test
	void omiteAutorQuandoLivroNaoTemAutores() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenReturn("ok");

		useCase.executar(livro);

		verify(gemini).executar("Escreva em português um sumário do livro \"Dom Casmurro\". Responda apenas com o sumário.");
	}

	@Test
	void reaproveitaConsultaEmSegundoPlanoEDescartaFalhas() throws Exception {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenThrow(new IllegalStateException("falha")).thenReturn("ok");

		CompletableFuture<String> falha = useCase.executarEmSegundoPlano(livro);
		assertThatThrownBy(() -> falha.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);

		CompletableFuture<String> sucesso = useCase.executarEmSegundoPlano(livro);
		assertThat(sucesso.get(5, TimeUnit.SECONDS)).isEqualTo("ok");
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(sucesso);
		verify(gemini, times(2)).executar(anyString());
	}

	@Test
	void lancaErroQuandoLivroSemTitulo() {
		assertThatThrownBy(() -> useCase.executar(new Livro())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.executar(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.executarEmSegundoPlano(new Livro()))
				.isInstanceOf(IllegalArgumentException.class);
		verifyNoInteractions(gemini);
	}
}
