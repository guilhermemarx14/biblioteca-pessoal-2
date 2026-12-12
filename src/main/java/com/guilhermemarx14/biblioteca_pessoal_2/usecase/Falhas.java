package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/** Descreve em uma linha curta por que uma busca em segundo plano falhou. */
final class Falhas {

	private static final int TAMANHO_MAXIMO = 200;

	private Falhas() {
	}

	static String descrever(Exception e) {
		if (e instanceof InterruptedException) {
			Thread.currentThread().interrupt();
			return "interrompida";
		}
		if (e instanceof TimeoutException) {
			return "tempo esgotado";
		}
		Throwable causa = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
		String motivo = causa.getMessage() == null ? causa.getClass().getSimpleName()
				: causa.getMessage().replaceAll("\\s+", " ").strip();
		return motivo.length() > TAMANHO_MAXIMO ? motivo.substring(0, TAMANHO_MAXIMO) + "…" : motivo;
	}
}
