package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;

class FalhasTest {

	@Test
	void descreveTempoEsgotado() {
		assertThat(Falhas.descrever(new TimeoutException("qualquer"))).isEqualTo("tempo esgotado");
	}

	@Test
	void descreveInterrupcaoEPreservaOSinalDaThread() {
		try {
			assertThat(Falhas.descrever(new InterruptedException())).isEqualTo("interrompida");
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();
		}
	}

	@Test
	void usaACausaQuandoAFalhaVemEmbrulhadaEmExecutionException() {
		Exception e = new ExecutionException(new IllegalStateException("Gemini fora do ar"));

		assertThat(Falhas.descrever(e)).isEqualTo("Gemini fora do ar");
	}

	@Test
	void usaAPropriaExcecaoQuandoNaoHaCausa() {
		assertThat(Falhas.descrever(new ExecutionException("sem causa", null))).isEqualTo("sem causa");
		assertThat(Falhas.descrever(new IllegalArgumentException("inválido"))).isEqualTo("inválido");
	}

	@Test
	void usaONomeDaClasseQuandoNaoHaMensagem() {
		assertThat(Falhas.descrever(new IllegalStateException())).isEqualTo("IllegalStateException");
		assertThat(Falhas.descrever(new ExecutionException(new NullPointerException()))).isEqualTo("NullPointerException");
	}

	@Test
	void reduzQuebrasDeLinhaEEspacosAUmaLinhaCurta() {
		assertThat(Falhas.descrever(new RuntimeException("  erro\n\tem   várias\r\nlinhas  ")))
				.isEqualTo("erro em várias linhas");
	}

	@Test
	void cortaMensagemLongaNoLimiteComReticencias() {
		assertThat(Falhas.descrever(new RuntimeException("a".repeat(200)))).isEqualTo("a".repeat(200));
		assertThat(Falhas.descrever(new RuntimeException("a".repeat(201)))).isEqualTo("a".repeat(200) + "…");
	}
}
