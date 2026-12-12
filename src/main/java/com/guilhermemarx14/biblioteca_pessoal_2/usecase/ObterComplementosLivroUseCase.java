package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;

/**
 * Busca, antes de o livro ser gravado, a imagem da capa, o sumário e a história dos autores que ainda não a têm. As
 * três buscas rodam em paralelo e o resultado só sai quando todas terminam. Nenhuma toca no banco: quem chama grava
 * os resultados na própria thread (o banco tem uma única conexão, que ela mantém enquanto aguarda).
 */
@Component
public class ObterComplementosLivroUseCase {

	private static final long TEMPO_MAXIMO_SEGUNDOS = 120;

	private final ObterCapaLivroUseCase obterCapa;
	private final ObterSumarioLivroUseCase obterSumario;
	private final PreencherHistoriaAutoresUseCase preencherHistoria;

	public ObterComplementosLivroUseCase(ObterCapaLivroUseCase obterCapa, ObterSumarioLivroUseCase obterSumario,
			PreencherHistoriaAutoresUseCase preencherHistoria) {
		this.obterCapa = obterCapa;
		this.obterSumario = obterSumario;
		this.preencherHistoria = preencherHistoria;
	}

	/**
	 * Resultado das buscas. {@code imagem} e {@code sumario} ficam nulos quando não foram obtidos; {@code falhas}
	 * descreve cada busca que falhou, como "o sumário (motivo)".
	 */
	public record Complementos(String imagem, String sumario, Map<String, String> historias, List<String> falhas) {
	}

	/** O livro dado é um rascunho (ainda não gravado); a imagem e o sumário que ele já trouxer não são buscados. */
	public Complementos executar(Livro rascunho) {
		CompletableFuture<Optional<String>> imagem = iniciar(() -> obterCapa.buscarEmSegundoPlano(rascunho));
		CompletableFuture<String> sumario = iniciar(() -> obterSumario.buscarEmSegundoPlano(rascunho));
		PreencherHistoriaAutoresUseCase.Pendente historias = preencherHistoria
				.iniciar(rascunho.getAutores().stream().map(Autor::getNomeAutor).toList());

		List<String> falhas = new ArrayList<>();
		String urlImagem = null;
		try {
			urlImagem = imagem.get(TEMPO_MAXIMO_SEGUNDOS, TimeUnit.SECONDS).orElse(null);
		} catch (Exception e) {
			falhas.add("a imagem (" + Falhas.descrever(e) + ")");
		}
		String textoSumario = null;
		try {
			textoSumario = sumario.get(TEMPO_MAXIMO_SEGUNDOS, TimeUnit.SECONDS);
		} catch (Exception e) {
			falhas.add("o sumário (" + Falhas.descrever(e) + ")");
		}
		PreencherHistoriaAutoresUseCase.Obtidas obtidas = historias.concluir();
		falhas.addAll(obtidas.falhas());
		return new Complementos(urlImagem, textoSumario, obtidas.historias(), falhas);
	}

	private <T> CompletableFuture<T> iniciar(Supplier<CompletableFuture<T>> busca) {
		try {
			return busca.get();
		} catch (RuntimeException e) {
			return CompletableFuture.failedFuture(e);
		}
	}
}
