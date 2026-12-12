package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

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
	private final String modeloReserva;
	private final String nivelRaciocinio;
	private final long pausaMs;

	/** Cota diária do modelo esgotada (429): ao contrário de outras falhas, o próximo modelo pode ainda ter cota. */
	private static class CotaEsgotadaException extends IllegalStateException {

		CotaEsgotadaException(String mensagem, Throwable causa) {
			super(mensagem, causa);
		}
	}

	@Autowired
	public ConsultarGeminiUseCase(ObjectProvider<RestClient.Builder> restClientBuilder,
			@Value("${gemini.api-key:}") String apiKey, @Value("${gemini.model:gemini-3.5-flash-lite}") String modelo,
			@Value("${gemini.thinking-level:}") String nivelRaciocinio,
			@Value("${gemini.model-reserva:}") String modeloReserva) {
		this(restClientBuilder.getIfAvailable(RestClient::builder), apiKey, modelo, nivelRaciocinio, PAUSA_PADRAO_MS,
				modeloReserva);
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
		this(restClientBuilder, apiKey, modelo, nivelRaciocinio, pausaMs, "");
	}

	ConsultarGeminiUseCase(RestClient.Builder restClientBuilder, String apiKey, String modelo,
			String nivelRaciocinio, long pausaMs, String modeloReserva) {
		this.restClient = restClientBuilder.baseUrl(BASE_URL).build();
		this.apiKey = apiKey;
		this.modelo = modelo;
		this.modeloReserva = modeloReserva == null ? "" : modeloReserva.strip();
		this.nivelRaciocinio = nivelRaciocinio == null ? "" : nivelRaciocinio.strip();
		this.pausaMs = pausaMs;
	}

	public String executar(String pergunta) {
		return executar(pergunta, modelo);
	}

	/**
	 * Consulta um modelo específico; cada modelo tem a sua própria cota de uso no Gemini. Se a cota dele estiver
	 * esgotada, tenta o modelo principal e, por fim, o modelo de reserva, para a consulta não falhar enquanto algum
	 * modelo ainda tem cota.
	 */
	public String executar(String pergunta, String modeloEscolhido) {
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

		List<String> candidatos = Stream.of(modeloEscolhido, modelo, modeloReserva)
				.filter(candidato -> candidato != null && !candidato.isBlank()).map(String::strip).distinct().toList();
		CotaEsgotadaException ultima = null;
		for (String candidato : candidatos) {
			try {
				return extrairTexto(enviar(corpo, candidato));
			} catch (CotaEsgotadaException e) {
				ultima = e;
			}
		}
		throw new IllegalStateException("Cota de uso do Gemini esgotada para "
				+ (candidatos.size() == 1 ? "o modelo " : "os modelos ") + String.join(" e ", candidatos)
				+ "; tente mais tarde", ultima);
	}

	// Demanda alta (503) costuma ser passageira, então tenta de novo antes de desistir. Cota excedida (429) não é
	// repetida: no plano gratuito ela é diária, e cada nova tentativa só gastaria mais da cota.
	private Map<?, ?> enviar(Map<String, Object> corpo, String modeloUsado) {
		for (int tentativa = 1;; tentativa++) {
			try {
				return restClient.post()
						.uri("/models/{modelo}:generateContent", modeloUsado)
						.header("x-goog-api-key", apiKey)
						.contentType(MediaType.APPLICATION_JSON)
						.body(corpo)
						.retrieve()
						.body(Map.class);
			} catch (RestClientResponseException e) {
				if (e.getStatusCode().value() == 429) {
					throw new CotaEsgotadaException("Cota de uso do Gemini esgotada para o modelo " + modeloUsado, e);
				}
				if (tentativa < MAXIMO_TENTATIVAS && e.getStatusCode().value() == 503) {
					pausar(tentativa);
					continue;
				}
				throw new IllegalStateException("Falha ao consultar o Gemini: " + e.getMessage(), e);
			} catch (RestClientException e) {
				throw new IllegalStateException("Falha ao consultar o Gemini: " + e.getMessage(), e);
			}
		}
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
