package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ConsultarGeminiUseCase {

	private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

	private final RestClient restClient;
	private final String apiKey;
	private final String modelo;

	@Autowired
	public ConsultarGeminiUseCase(@Value("${gemini.api-key:}") String apiKey,
			@Value("${gemini.model:gemini-3.8-flash}") String modelo) {
		this(RestClient.builder(), apiKey, modelo);
	}

	ConsultarGeminiUseCase(RestClient.Builder restClientBuilder, String apiKey, String modelo) {
		this.restClient = restClientBuilder.baseUrl(BASE_URL).build();
		this.apiKey = apiKey;
		this.modelo = modelo;
	}

	public String executar(String pergunta) {
		if (pergunta == null || pergunta.isBlank()) {
			throw new IllegalArgumentException("A pergunta é obrigatória");
		}
		if (apiKey == null || apiKey.isBlank()) {
			throw new IllegalStateException("A chave da API do Gemini não foi configurada (gemini.api-key)");
		}

		Map<String, Object> corpo = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", pergunta.strip())))));

		Map<?, ?> resposta;
		try {
			resposta = restClient.post()
					.uri("/models/{modelo}:generateContent", modelo)
					.header("x-goog-api-key", apiKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(corpo)
					.retrieve()
					.body(Map.class);
		} catch (RestClientException e) {
			throw new IllegalStateException("Falha ao consultar o Gemini: " + e.getMessage(), e);
		}

		return extrairTexto(resposta);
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
