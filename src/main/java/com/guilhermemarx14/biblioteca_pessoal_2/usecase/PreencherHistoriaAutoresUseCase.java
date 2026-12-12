package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.service.AutorService;

/**
 * Busca a história dos autores que ainda não a têm, antes de eles serem gravados, e depois a grava na tabela
 * autor_historia. A busca só usa o Gemini; a gravação fica a cargo de quem chama, na própria thread, pois o banco tem
 * uma única conexão, que a thread da requisição mantém enquanto aguarda.
 */
@Component
public class PreencherHistoriaAutoresUseCase {

	private static final long TEMPO_MAXIMO_SEGUNDOS = 120;

	private final AutorService autorService;
	private final ObterHistoriaAutorUseCase obterHistoria;

	public PreencherHistoriaAutoresUseCase(AutorService autorService, ObterHistoriaAutorUseCase obterHistoria) {
		this.autorService = autorService;
		this.obterHistoria = obterHistoria;
	}

	/**
	 * Histórias obtidas, com o nome do autor em minúsculas como chave, e uma descrição por falha, como "a história de
	 * X (motivo)".
	 */
	public record Obtidas(Map<String, String> historias, List<String> falhas) {

		public static final Obtidas VAZIA = new Obtidas(Map.of(), List.of());
	}

	/** Buscas já iniciadas, que ainda precisam ser aguardadas. */
	@FunctionalInterface
	public interface Pendente {

		/** Aguarda as buscas. Uma falha não impede o resultado das demais. */
		Obtidas concluir();
	}

	private record Busca(String nome, CompletableFuture<String> futuro) {
	}

	/**
	 * Inicia, em segundo plano, a busca da história dos autores com esses nomes que ainda não a têm. Separado de
	 * {@link Pendente#concluir} para que outras buscas do chamador rodem ao mesmo tempo.
	 */
	public Pendente iniciar(Collection<String> nomes) {
		Map<String, Busca> buscas = new LinkedHashMap<>();
		for (String nome : nomes) {
			if (nome == null || nome.isBlank()) {
				continue;
			}
			String limpo = nome.strip();
			if (buscas.containsKey(chave(limpo)) || autorService.possuiHistoriaPorNome(limpo)) {
				continue;
			}
			buscas.put(chave(limpo), new Busca(limpo, iniciar(limpo)));
		}
		return () -> concluir(buscas.values());
	}

	/** Grava as histórias obtidas dos autores que ainda não têm uma. */
	public void gravar(Collection<Autor> autores, Map<String, String> historias) {
		for (Autor autor : autores) {
			String historia = historias.get(chave(autor.getNomeAutor()));
			if (historia != null && autor.getId() != null && !autorService.possuiHistoria(autor.getId())) {
				autorService.salvarHistoria(autor.getId(), historia);
			}
		}
	}

	private CompletableFuture<String> iniciar(String nome) {
		try {
			return obterHistoria.buscarEmSegundoPlano(nome);
		} catch (RuntimeException e) {
			return CompletableFuture.failedFuture(e);
		}
	}

	private Obtidas concluir(Collection<Busca> buscas) {
		Map<String, String> historias = new LinkedHashMap<>();
		List<String> falhas = new ArrayList<>();
		for (Busca busca : buscas) {
			try {
				historias.put(chave(busca.nome()), busca.futuro().get(TEMPO_MAXIMO_SEGUNDOS, TimeUnit.SECONDS));
			} catch (Exception e) {
				falhas.add("a história de " + busca.nome() + " (" + Falhas.descrever(e) + ")");
			}
		}
		return new Obtidas(historias, falhas);
	}

	private static String chave(String nome) {
		return nome.strip().toLowerCase(Locale.ROOT);
	}
}
