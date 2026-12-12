package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;

import jakarta.annotation.PreDestroy;

@Component
public class ObterSumarioLivroUseCase {

	private final ConsultarGeminiUseCase consultarGemini;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	// Chaveado pela pergunta: reaproveita sumários já pedidos e muda se título ou autores mudarem
	private final Map<String, CompletableFuture<String>> sumarios = new ConcurrentHashMap<>();

	public ObterSumarioLivroUseCase(ConsultarGeminiUseCase consultarGemini) {
		this.consultarGemini = consultarGemini;
	}

	public String executar(Livro livro) {
		return consultarGemini.executar(montarPergunta(livro));
	}

	/**
	 * Inicia a consulta ao Gemini em segundo plano (ou devolve a já iniciada). A pergunta é montada na
	 * thread chamadora, pois os autores do livro são carregados sob demanda. Falhas não ficam em cache.
	 */
	public CompletableFuture<String> executarEmSegundoPlano(Livro livro) {
		String pergunta = montarPergunta(livro);
		return sumarios.computeIfAbsent(pergunta, p -> CompletableFuture.supplyAsync(() -> {
			try {
				return consultarGemini.executar(p);
			} catch (RuntimeException e) {
				sumarios.remove(p);
				throw e;
			}
		}, executor));
	}

	@PreDestroy
	void encerrar() {
		executor.shutdownNow();
	}

	private String montarPergunta(Livro livro) {
		if (livro == null || livro.getTitulo() == null || livro.getTitulo().isBlank()) {
			throw new IllegalArgumentException("O livro precisa ter um título");
		}

		String autores = livro.getAutores().stream()
				.map(autor -> autor.getNomeAutor())
				.collect(Collectors.joining(", "));

		StringBuilder pergunta = new StringBuilder("Escreva em português um sumário do livro \"")
				.append(livro.getTitulo().strip()).append("\"");
		if (!autores.isBlank()) {
			pergunta.append(" de ").append(autores);
		}
		pergunta.append(". Responda apenas com o sumário.");

		return pergunta.toString();
	}
}
