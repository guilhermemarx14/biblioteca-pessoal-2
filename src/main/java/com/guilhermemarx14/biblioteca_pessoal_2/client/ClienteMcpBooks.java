package com.guilhermemarx14.biblioteca_pessoal_2.client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente mínimo do servidor MCP "Books" (https://mcpmarket.com/server/books-1), que roda como processo local e
 * conversa por JSON-RPC em linhas via stdin/stdout. Cada chamada inicia o servidor, executa uma ferramenta e o encerra.
 */
@Component
public class ClienteMcpBooks {

	private static final String VERSAO_PROTOCOLO = "2025-06-18";

	private final JsonMapper mapper = JsonMapper.builder().build();
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	private final List<String> comando;
	private final long timeoutSegundos;

	@Autowired
	public ClienteMcpBooks(@Value("${mcp.books.comando:npx -y mcp-books}") String comando,
			@Value("${mcp.books.timeout-segundos:90}") long timeoutSegundos) {
		this(montarComando(comando), timeoutSegundos);
	}

	public ClienteMcpBooks(List<String> comando, long timeoutSegundos) {
		this.comando = List.copyOf(comando);
		this.timeoutSegundos = timeoutSegundos;
	}

	// No Windows o npx é um script .cmd, que só é resolvido pelo interpretador de comandos
	private static List<String> montarComando(String comando) {
		List<String> partes = new ArrayList<>();
		if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
			partes.add("cmd");
			partes.add("/c");
		}
		partes.addAll(List.of(comando.trim().split("\\s+")));
		return partes;
	}

	public Map<String, Object> chamarFerramenta(String ferramenta, Map<String, Object> argumentos) {
		Process processo;
		try {
			processo = new ProcessBuilder(comando).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		} catch (IOException e) {
			throw new IllegalStateException("Não foi possível iniciar o servidor MCP Books: " + e.getMessage(), e);
		}

		try {
			return CompletableFuture.supplyAsync(() -> conversar(processo, ferramenta, argumentos), executor)
					.get(timeoutSegundos, TimeUnit.SECONDS);
		} catch (TimeoutException e) {
			throw new IllegalStateException("O servidor MCP Books não respondeu a tempo", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Consulta ao servidor MCP Books interrompida", e);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof IllegalStateException causa) {
				throw causa;
			}
			throw new IllegalStateException("Falha ao consultar o servidor MCP Books: " + e.getCause().getMessage(),
					e.getCause());
		} finally {
			processo.destroyForcibly();
		}
	}

	@PreDestroy
	void encerrar() {
		executor.shutdownNow();
	}

	private Map<String, Object> conversar(Process processo, String ferramenta, Map<String, Object> argumentos) {
		try (BufferedWriter escritor = new BufferedWriter(
				new OutputStreamWriter(processo.getOutputStream(), StandardCharsets.UTF_8));
				BufferedReader leitor = new BufferedReader(
						new InputStreamReader(processo.getInputStream(), StandardCharsets.UTF_8))) {
			enviar(escritor, Map.of("jsonrpc", "2.0", "id", 1, "method", "initialize", "params",
					Map.of("protocolVersion", VERSAO_PROTOCOLO, "capabilities", Map.of(), "clientInfo",
							Map.of("name", "biblioteca-pessoal", "version", "1.0"))));
			aguardarResposta(leitor, 1);

			enviar(escritor, Map.of("jsonrpc", "2.0", "method", "notifications/initialized"));
			enviar(escritor, Map.of("jsonrpc", "2.0", "id", 2, "method", "tools/call", "params",
					Map.of("name", ferramenta, "arguments", argumentos)));

			return extrairResultado(aguardarResposta(leitor, 2));
		} catch (IOException e) {
			throw new IllegalStateException("Falha de comunicação com o servidor MCP Books: " + e.getMessage(), e);
		}
	}

	private void enviar(BufferedWriter escritor, Map<String, Object> mensagem) throws IOException {
		escritor.write(mapper.writeValueAsString(mensagem));
		escritor.newLine();
		escritor.flush();
	}

	private Map<?, ?> aguardarResposta(BufferedReader leitor, int id) throws IOException {
		String linha;
		while ((linha = leitor.readLine()) != null) {
			if (linha.isBlank()) {
				continue;
			}
			Map<?, ?> mensagem;
			try {
				mensagem = mapper.readValue(linha, Map.class);
			} catch (JacksonException e) {
				continue;
			}
			if (mensagem.get("id") instanceof Number numero && numero.intValue() == id) {
				if (mensagem.get("error") instanceof Map<?, ?> erro) {
					throw new IllegalStateException("O servidor MCP Books retornou erro: " + erro.get("message"));
				}
				return mensagem;
			}
		}
		throw new IllegalStateException("O servidor MCP Books encerrou sem responder");
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> extrairResultado(Map<?, ?> resposta) {
		if (!(resposta.get("result") instanceof Map<?, ?> resultado)) {
			throw new IllegalStateException("O servidor MCP Books retornou uma resposta inválida");
		}

		String texto = null;
		if (resultado.get("content") instanceof List<?> conteudo && !conteudo.isEmpty()
				&& conteudo.get(0) instanceof Map<?, ?> primeiro && primeiro.get("text") instanceof String t) {
			texto = t;
		}

		if (Boolean.TRUE.equals(resultado.get("isError"))) {
			throw new IllegalStateException("O servidor MCP Books retornou erro: " + texto);
		}
		if (resultado.get("structuredContent") instanceof Map<?, ?> estruturado) {
			return (Map<String, Object>) estruturado;
		}
		if (texto != null) {
			try {
				return mapper.readValue(texto, Map.class);
			} catch (JacksonException e) {
				throw new IllegalStateException("O servidor MCP Books retornou uma resposta que não é JSON", e);
			}
		}
		throw new IllegalStateException("O servidor MCP Books retornou uma resposta vazia");
	}
}
