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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

class ObterSumarioLivroUseCaseTest {

	private ConsultarGeminiUseCase gemini;
	private LivroService livroService;
	private ObterSumarioLivroUseCase useCase;

	@BeforeEach
	void setUp() {
		gemini = mock(ConsultarGeminiUseCase.class);
		livroService = mock(LivroService.class);
		useCase = new ObterSumarioLivroUseCase(gemini, livroService);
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
				"Escreva em português um sumário do livro \"Dom Casmurro\" de Machado de Assis. Responda apenas com o sumário, com no máximo 450 caracteres.");
	}

	@Test
	void cortaSumarioMaiorQueOLimite() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenReturn("a".repeat(600));

		String sumario = useCase.executar(livro);

						assertThat(sumario).hasSize(450).endsWith("…");
	}

	@Test
	void omiteAutorQuandoLivroNaoTemAutores() {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenReturn("ok");

		useCase.executar(livro);

		verify(gemini).executar("Escreva em português um sumário do livro \"Dom Casmurro\". Responda apenas com o sumário, com no máximo 450 caracteres.");
	}

	@Test
	void usaSumarioJaGravadoNoLivroSemConsultarOGemini() throws Exception {
		Livro livro = new Livro();
		livro.setId(1L);
		livro.setTitulo("Dom Casmurro");
		livro.setSumario("Sumário gravado");

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS)).isEqualTo("Sumário gravado");
		verifyNoInteractions(gemini);
	}

	@Test
	void buscarEmSegundoPlanoNaoGravaNoLivro() throws Exception {
		Livro livro = new Livro();
		livro.setId(7L);
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenReturn("Sumário novo");

		assertThat(useCase.buscarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS)).isEqualTo("Sumário novo");
		verifyNoInteractions(livroService);
	}

	@Test
	void gravaNoLivroOSumarioGeradoEmSegundoPlano() throws Exception {
		Livro livro = new Livro();
		livro.setId(7L);
		livro.setTitulo("Dom Casmurro");
		when(gemini.executar(anyString())).thenReturn("Sumário novo");

		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS)).isEqualTo("Sumário novo");
		verify(livroService).salvarSumario(7L, "Sumário novo");
	}

	@Test
	void naoRepeteConsultaEmAndamentoETentaDeNovoDepoisDeFalha() throws Exception {
		Livro livro = new Livro();
		livro.setTitulo("Dom Casmurro");
		CountDownLatch liberar = new CountDownLatch(1);
		when(gemini.executar(anyString())).thenAnswer(chamada -> {
			liberar.await();
			throw new IllegalStateException("falha");
		}).thenReturn("ok");

		CompletableFuture<String> emAndamento = useCase.executarEmSegundoPlano(livro);
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(emAndamento);
		liberar.countDown();
		assertThatThrownBy(() -> emAndamento.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);

		// A falha é entregue uma vez à página (sem nova chamada ao Gemini); só a consulta seguinte tenta de novo
		assertThat(useCase.executarEmSegundoPlano(livro)).isSameAs(emAndamento);
		verify(gemini, times(1)).executar(anyString());
		assertThat(useCase.executarEmSegundoPlano(livro).get(5, TimeUnit.SECONDS)).isEqualTo("ok");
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
