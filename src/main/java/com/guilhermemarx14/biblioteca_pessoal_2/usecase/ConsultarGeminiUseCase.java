package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ConsultarGeminiUseCase {

	private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
	private static final int MAXIMO_TENTATIVAS = 3;
	private static final long PAUSA_PADRAO_MS = 2000;

	private final RestClient restClient;
	private final String apiKey;
	private final String modelo;
	private final String nivelRaciocinio;
	private final long pausaMs;

	@Autowired
	public ConsultarGeminiUseCase(ObjectProvider<RestClient.Builder> restClientBuilder,
			@Value("${gemini.api-key:}") String apiKey, @Value("${gemini.model:gemini-3.8-flash}") String modelo,
			@Value("${gemini.thinking-level:}") String nivelRaciocinio) {
		this(restClientBuilder.getIfAvailable(RestClient::builder), apiKey, modelo, nivelRaciocinio);
	}

	ConsultarGeminiUseCase(RestClient.Builder restClientBuilder, String apiKey, String modelo) {
		this(restClientBuilder, apiKey, modelo, "");
	}

	ConsultarGeminiUseCase(RestClient.Builder restClientBuilder, String apiKey, String modelo,
			String nivelRaciocinio) {
		this(restClientBuilder, apiKey, modelo, nivelRaciocinio, PAUSA_PADRAO_MS);
	}

	ConsultarGeminiUseCase(RestClient.Builder restClientBuilder, String apiKey, String modelo,
			String nivelRaciocinio, long pausaMs) {
		this.restClient = restClientBuilder.baseUrl(BASE_URL).build();
		this.apiKey = apiKey;
		this.modelo = modelo;
		this.nivelRaciocinio = nivelRaciocinio == null ? "" : nivelRaciocinio.strip();
		this.pausaMs = pausaMs;
	}

	public String executar(String pergunta) {
		if (pergunta == null || pergunta.isBlank()) {
			throw new IllegalArgumentException("A pergunta é obrigatória");
		}
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException("A chave da API do Gemini não foi configurada (gemini.api-key)");
		}

		Map<String, Object> corpo = new HashMap<>();
		corpo.put("contents", List.of(Map.of("parts", List.of(Map.of("text", pergunta.strip())))));
		// Menos "raciocínio" do modelo reduz bastante o tempo de resposta em tarefas simples
		if (!nivelRaciocinio.isEmpty()) {
			corpo.put("generationConfig",
					Map.of("thinkingConfig", Map.of("thinkingLevel", nivelRaciocinio.toLowerCase(Locale.ROOT))));
		}

		Map<?, ?> resposta = enviar(corpo);
		return extrairTexto(resposta);
	}

	// Demanda alta (503) e limite de uso (429) costumam ser passageiros, então tenta de novo antes de desistir
	private Map<?, ?> enviar(Map<String, Object> corpo) {
		for (int tentativa = 1;; tentativa++) {
			try {
				return restClient.post()
						.uri("/models/{modelo}:generateContent", modelo)
						.header("x-goog-api-key", apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.body(corpo)
						.retrieve()
						.body(Map.class);
			} catch (RestClientResponseException e) {
				if (tentativa < MAXIMO_TENTATIVAS && passageiro(e)) {
					pausar(tentativa);
					continue;
				}
				throw new IllegalStateException("Falha ao consultar o Gemini: " + e.getMessage(), e);
			} catch (RestClientException e) {
				throw new IllegalStateException("Falha ao consultar o Gemini: " + e.getMessage(), e);
			}
		}
	}

	private boolean passageiro(RestClientResponseException e) {
		int status = e.getStatusCode().value();
		return status == 503 || status == 429;
	}

	private void pausar(int tentativa) {
		try {
			Thread.sleep(pausaMs * tentativa);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Consulta ao Gemini interrompida", e);
		}
	}

	private String extrairTexto(Map<?, ?> resposta) {
		if (resposta != null && resposta.get("candidates") instanceof List<?> candidatos && !candidatos.isEmpty()
				&& candidatos.get(0) instanceof Map<?, ?> candidato
				&& candidato.get("content") instanceof Map<?, ?> conteudo
				&& conteudo.get("parts") instanceof List<?> partes) {
			StringBuilder texto = new StringBuilder();
			for (Object parte : partes) {
				if (parte instanceof Map<?, ?> p && p.get("text") instanceof String t) {
					texto.append(t);
				}
			}
			if (!texto.isEmpty()) {
				return texto.toString();
			}
		}
		throw new IllegalStateException("O Gemini não retornou uma resposta");
	}
}
