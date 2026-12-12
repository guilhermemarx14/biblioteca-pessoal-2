package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

import jakarta.annotation.PreDestroy;

@Component
public class ObterSumarioLivroUseCase {

	static final int LIMITE_CARACTERES = 450;

	private final ConsultarGeminiUseCase consultarGemini;
	private final LivroService livroService;
	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
	// Busca mais recente de cada pergunta: enquanto em andamento é reaproveitada. Concluída, a da página (que grava) é
	// entregue uma vez e liberada; a de quem espera o resultado é substituída por uma nova
	private final Map<String, CompletableFuture<String>> sumarios = new ConcurrentHashMap<>();

	public ObterSumarioLivroUseCase(ConsultarGeminiUseCase consultarGemini, LivroService livroService) {
		this.consultarGemini = consultarGemini;
		this.livroService = livroService;
	}

	public String executar(Livro livro) {
		return limitar(consultarGemini.executar(montarPergunta(livro)));
	}

	/**
	 * Devolve o sumário já gravado no livro ou, se não houver, inicia a consulta ao Gemini em segundo plano (ou devolve
	 * a já iniciada) e grava o resultado no livro ao terminar. Serve a quem não espera pelo resultado. A pergunta é
	 * montada na thread chamadora, pois os autores do livro são carregados sob demanda.
	 */
	public CompletableFuture<String> executarEmSegundoPlano(Livro livro) {
		return iniciar(livro, true);
	}

	/**
	 * Como {@link #executarEmSegundoPlano}, mas sem gravar: quem espera o resultado deve gravá-lo na própria thread. O
	 * banco tem uma única conexão, que a thread da requisição mantém enquanto aguarda; gravar de outra thread nesse
	 * período trava até o tempo da conexão esgotar.
	 */
	public CompletableFuture<String> buscarEmSegundoPlano(Livro livro) {
		return iniciar(livro, false);
	}

	private CompletableFuture<String> iniciar(Livro livro, boolean gravar) {
		String pergunta = montarPergunta(livro);
		if (livro.getSumario() != null && !livro.getSumario().isBlank()) {
			return CompletableFuture.completedFuture(livro.getSumario());
		}

		Long id = livro.getId();
		@SuppressWarnings("unchecked")
		CompletableFuture<String>[] entregue = new CompletableFuture[1];
		sumarios.compute(pergunta + "|" + gravar, (chave, atual) -> {
			if (atual != null && (!atual.isDone() || gravar)) {
				entregue[0] = atual;
				// Concluída é entregue uma única vez (a página para de consultar ao recebê-la); a visita seguinte
				// tenta de novo. Sem isso, cada consulta da página chamaria o Gemini outra vez, sem parar.
				return atual.isDone() ? null : atual;
			}
			entregue[0] = CompletableFuture.supplyAsync(() -> {
				String sumario = limitar(consultarGemini.executar(pergunta));
				if (gravar && id != null) {
					livroService.salvarSumario(id, sumario);
				}
				return sumario;
			}, executor);
			return entregue[0];
		});
		return entregue[0];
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
		pergunta.append(". Responda apenas com o sumário, com no máximo ").append(LIMITE_CARACTERES)
				.append(" caracteres.");

		return pergunta.toString();
	}

	// O modelo pode ignorar o limite pedido na pergunta, então o texto também é cortado aqui
	private String limitar(String sumario) {
		String texto = sumario.strip();
		if (texto.length() <= LIMITE_CARACTERES) {
			return texto;
		}
		return texto.substring(0, LIMITE_CARACTERES - 1).stripTrailing() + "…";
	}
}
