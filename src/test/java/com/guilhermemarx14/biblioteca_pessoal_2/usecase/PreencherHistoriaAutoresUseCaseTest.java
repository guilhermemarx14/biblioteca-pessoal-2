package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.service.AutorService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase.Obtidas;

class PreencherHistoriaAutoresUseCaseTest {

	private AutorService autorService;
	private ObterHistoriaAutorUseCase obterHistoria;
	private PreencherHistoriaAutoresUseCase useCase;

	@BeforeEach
	void setUp() {
		autorService = mock(AutorService.class);
		obterHistoria = mock(ObterHistoriaAutorUseCase.class);
		useCase = new PreencherHistoriaAutoresUseCase(autorService, obterHistoria);
	}

	private static Autor autor(Long id, String nome) {
		Autor autor = new Autor(nome);
		autor.setId(id);
		return autor;
	}

	@Test
	void buscaAHistoriaDosAutoresQueAindaNaoATemSemGravarNada() {
		when(obterHistoria.buscarEmSegundoPlano("Machado de Assis"))
				.thenReturn(CompletableFuture.completedFuture("História 1"));
		when(obterHistoria.buscarEmSegundoPlano("Clarice Lispector"))
				.thenReturn(CompletableFuture.completedFuture("História 2"));

		Obtidas obtidas = useCase.iniciar(List.of("Machado de Assis", "Clarice Lispector")).concluir();

		assertThat(obtidas.falhas()).isEmpty();
		assertThat(obtidas.historias()).containsEntry("machado de assis", "História 1")
				.containsEntry("clarice lispector", "História 2");
		verify(autorService, never()).salvarHistoria(anyLong(), anyString());
	}

	@Test
	void naoBuscaDeNovoQuemJaTemHistoriaNemNomesRepetidosOuEmBranco() {
		when(autorService.possuiHistoriaPorNome("Machado de Assis")).thenReturn(true);
		when(obterHistoria.buscarEmSegundoPlano("Clarice Lispector"))
				.thenReturn(CompletableFuture.completedFuture("História 2"));

		Obtidas obtidas = useCase
				.iniciar(java.util.Arrays.asList("Machado de Assis", " Clarice Lispector ", "clarice lispector", " ", null))
				.concluir();

		assertThat(obtidas.historias()).containsOnlyKeys("clarice lispector");
		verify(obterHistoria).buscarEmSegundoPlano("Clarice Lispector");
		verify(obterHistoria, never()).buscarEmSegundoPlano("Machado de Assis");
	}

	@Test
	void umaFalhaNaoImpedeAsDemais() {
		when(obterHistoria.buscarEmSegundoPlano("Machado de Assis"))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Gemini fora do ar")));
		when(obterHistoria.buscarEmSegundoPlano("Clarice Lispector"))
				.thenReturn(CompletableFuture.completedFuture("História 2"));

		Obtidas obtidas = useCase.iniciar(List.of("Machado de Assis", "Clarice Lispector")).concluir();

		assertThat(obtidas.falhas()).containsExactly("a história de Machado de Assis (Gemini fora do ar)");
		assertThat(obtidas.historias()).containsOnlyKeys("clarice lispector");
	}

	@Test
	void falhaAoIniciarABuscaViraFalhaSemImpedirAsDemais() {
		when(obterHistoria.buscarEmSegundoPlano("Machado de Assis"))
				.thenThrow(new IllegalArgumentException("nome inválido"));
		when(obterHistoria.buscarEmSegundoPlano("Clarice Lispector"))
				.thenReturn(CompletableFuture.completedFuture("História 2"));

		Obtidas obtidas = useCase.iniciar(List.of("Machado de Assis", "Clarice Lispector")).concluir();

		assertThat(obtidas.falhas()).containsExactly("a história de Machado de Assis (nome inválido)");
		assertThat(obtidas.historias()).containsOnlyKeys("clarice lispector");
	}

	@Test
	void gravaAsHistoriasObtidasDosAutoresQueAindaNaoATem() {
		Autor machado = autor(1L, "Machado de Assis");
		Autor clarice = autor(2L, "Clarice Lispector");
		Autor jaTem = autor(3L, "José de Alencar");
		when(autorService.possuiHistoria(3L)).thenReturn(true);

		useCase.gravar(List.of(machado, clarice, jaTem),
				Map.of("machado de assis", "História 1", "clarice lispector", "História 2", "josé de alencar", "Outra"));

		verify(autorService).salvarHistoria(1L, "História 1");
		verify(autorService).salvarHistoria(2L, "História 2");
		verify(autorService, never()).salvarHistoria(3L, "Outra");
	}

	@Test
	void naoGravaAutorSemHistoriaObtidaNemSemId() {
		useCase.gravar(List.of(autor(1L, "Machado de Assis"), autor(null, "Sem Id")),
				Map.of("sem id", "História"));

		verify(autorService, never()).salvarHistoria(anyLong(), anyString());
	}

	@Test
	void semNomesNadaEBuscado() {
		assertThat(useCase.iniciar(List.of()).concluir()).isEqualTo(new Obtidas(Map.of(), List.of()));
		verifyNoInteractions(obterHistoria);
	}
}