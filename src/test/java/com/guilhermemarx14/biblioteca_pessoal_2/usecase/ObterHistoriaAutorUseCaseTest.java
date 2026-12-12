package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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

class ObterHistoriaAutorUseCaseTest {

	private ConsultarGeminiUseCase gemini;
	private ObterHistoriaAutorUseCase useCase;

	@BeforeEach
	void setUp() {
		gemini = mock(ConsultarGeminiUseCase.class);
		useCase = new ObterHistoriaAutorUseCase(gemini, "modelo-historia");
	}

	@Test
	void enviaONomeDoAutorAoGeminiERetornaAHistoria() {
		when(gemini.executar(anyString(), eq("modelo-historia"))).thenReturn("  Nasceu no Rio de Janeiro. ");

		assertThat(useCase.executar("  Machado de Assis ")).isEqualTo("Nasceu no Rio de Janeiro.");
		verify(gemini).executar(
				"Escreva em português um resumo da história de vida e da obra do autor \"Machado de Assis\". Responda apenas com o texto, com no máximo 950 caracteres.",
				"modelo-historia");
	}

	@Test
	void cortaHistoriaMaiorQueOLimite() {
		when(gemini.executar(anyString(), eq("modelo-historia"))).thenReturn("a".repeat(1500));

		assertThat(useCase.executar("Machado de Assis")).hasSize(950).endsWith("…");
	}

	@Test
	void naoRepeteBuscaEmAndamentoETentaDeNovoDepoisDeFalha() throws Exception {
		CountDownLatch liberar = new CountDownLatch(1);
		when(gemini.executar(anyString(), eq("modelo-historia"))).thenAnswer(chamada -> {
			liberar.await();
			throw new IllegalStateException("falha");
		}).thenReturn("ok");

		CompletableFuture<String> emAndamento = useCase.buscarEmSegundoPlano("Machado de Assis");
		assertThat(useCase.buscarEmSegundoPlano("machado de assis")).isSameAs(emAndamento);
		liberar.countDown();
		assertThatThrownBy(() -> emAndamento.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(IllegalStateException.class);

		assertThat(useCase.buscarEmSegundoPlano("Machado de Assis").get(5, TimeUnit.SECONDS)).isEqualTo("ok");
		verify(gemini, times(2)).executar(anyString(), eq("modelo-historia"));
	}

	@Test
	void lancaErroQuandoNomeVazio() {
		assertThatThrownBy(() -> useCase.executar(" ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> useCase.buscarEmSegundoPlano(null)).isInstanceOf(IllegalArgumentException.class);
		verifyNoInteractions(gemini);
	}
}
