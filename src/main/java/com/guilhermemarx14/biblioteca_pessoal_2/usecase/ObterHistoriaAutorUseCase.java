package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Obtém do Gemini a história de um autor. Não acessa o banco: quem espera o resultado deve gravá-lo na própria
 * thread, pois o banco tem uma única conexão, que a thread da requisição mantém enquanto aguarda.
 */
@Component
public class ObterHistoriaAutorUseCase {

	// A coluna autor_historia.historia comporta 1000 caracteres; a folga evita estourá-la
	static final int LIMITE_CARACTERES = 950;

	private final ConsultarGeminiUseCase consultarGemini;
	// Modelo próprio para a história: cada modelo tem a sua cota no Gemini, assim a história não consome a do sumário
	private final String modelo;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	// Busca mais recente de cada autor: enquanto em andamento é reaproveitada; depois de concluída, é substituída
	private final Map<String, CompletableFuture<String>> historias = new ConcurrentHashMap<>();

	@Autowired
	public ObterHistoriaAutorUseCase(ConsultarGeminiUseCase consultarGemini,
			@Value("${gemini.model-historia:}") String modelo) {
		this.consultarGemini = consultarGemini;
		this.modelo = modelo;
	}

	ObterHistoriaAutorUseCase(ConsultarGeminiUseCase consultarGemini) {
		this(consultarGemini, "");
	}

	public String executar(String nomeAutor) {
		return limitar(consultarGemini.executar(montarPergunta(nomeAutor), modelo));
	}

	public CompletableFuture<String> buscarEmSegundoPlano(String nomeAutor) {
		String pergunta = montarPergunta(nomeAutor);
		String chave = nomeAutor.strip().toLowerCase(Locale.ROOT);
		return historias.compute(chave, (c, atual) -> atual != null && !atual.isDone() ? atual
				: CompletableFuture.supplyAsync(() -> limitar(consultarGemini.executar(pergunta, modelo)), executor));
	}

	@PreDestroy
	void encerrar() {
		executor.shutdownNow();
	}

	private String montarPergunta(String nomeAutor) {
		if (nomeAutor == null || nomeAutor.isBlank()) {
			throw new IllegalArgumentException("O nome do autor é obrigatório");
		}
		return "Escreva em português um resumo da história de vida e da obra do autor \"" + nomeAutor.strip()
				+ "\". Responda apenas com o texto, com no máximo " + LIMITE_CARACTERES + " caracteres.";
	}

	// O modelo pode ignorar o limite pedido na pergunta, então o texto também é cortado aqui
	private String limitar(String historia) {
		String texto = historia.strip();
		if (texto.length() <= LIMITE_CARACTERES) {
			return texto;
		}
		return texto.substring(0, LIMITE_CARACTERES - 1).stripTrailing() + "…";
	}
}
