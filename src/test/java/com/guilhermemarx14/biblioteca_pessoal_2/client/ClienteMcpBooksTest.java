package com.guilhermemarx14.biblioteca_pessoal_2.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ClienteMcpBooksTest {

	@Test
	void conversaComServidorMcpEDevolveOResultadoDaFerramenta() throws Exception {
		ClienteMcpBooks cliente = new ClienteMcpBooks(comandoDoServidorFalso(), 30);

		Map<String, Object> resultado = cliente.chamarFerramenta("search_items", Map.of("query", "dom casmurro"));

		assertThat(resultado).containsEntry("rows", List.of(Map.of("source", "archive", "identifier", "abc")));
	}

	@Test
	void lancaErroQuandoServidorNaoPodeSerIniciado() {
		ClienteMcpBooks cliente = new ClienteMcpBooks(List.of("comando-que-nao-existe-mcp"), 5);

		assertThatThrownBy(() -> cliente.chamarFerramenta("search_items", Map.of()))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("iniciar");
	}

	private static List<String> comandoDoServidorFalso() throws Exception {
		Path classes = Path.of(ServidorMcpFalso.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
		return List.of(java, "-cp", classes.toString(), ServidorMcpFalso.class.getName());
	}

	/** Servidor MCP mínimo que responde ao initialize e ao tools/call, sem depender de Node. */
	public static class ServidorMcpFalso {

		public static void main(String[] args) throws Exception {
			BufferedReader entrada = new BufferedReader(new InputStreamReader(System.in));
			String linha;
			while ((linha = entrada.readLine()) != null) {
				if (linha.contains("\"tools/call\"")) {
					System.out.println("{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":{\"content\":[{\"type\":\"text\","
							+ "\"text\":\"{\\\"rows\\\":[{\\\"source\\\":\\\"archive\\\",\\\"identifier\\\":\\\"abc\\\"}]}\"}]}}");
				} else if (linha.contains("\"initialize\"")) {
					System.out.println("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{}}");
				}
				System.out.flush();
			}
		}
	}
}
