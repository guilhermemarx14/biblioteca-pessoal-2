package com.guilhermemarx14.biblioteca_pessoal_2.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.ObterComplementosLivroUseCase.Complementos;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase.Obtidas;

class ObterComplementosLivroUseCaseTest {

	private ObterCapaLivroUseCase obterCapa;
	private ObterSumarioLivroUseCase obterSumario;
	private PreencherHistoriaAutoresUseCase preencherHistoria;
	private ObterComplementosLivroUseCase useCase;
	private Livro rascunho;

	@BeforeEach
	void setUp() {
		obterCapa = mock(ObterCapaLivroUseCase.class);
		obterSumario = mock(ObterSumarioLivroUseCase.class);
		preencherHistoria = mock(PreencherHistoriaAutoresUseCase.class);
		useCase = new ObterComplementosLivroUseCase(obterCapa, obterSumario, preencherHistoria);
		rascunho = new Livro();
		rascunho.setTitulo("Dom Casmurro");
		rascunho.getAutores().add(new Autor("Machado de Assis"));
		when(preencherHistoria.iniciar(List.of("Machado de Assis")))
				.thenReturn(() -> new Obtidas(Map.of("machado de assis", "História"), List.of()));
	}

	@Test
	void reuneImagemSumarioEHistoriasSemGravarNada() {
		when(obterCapa.buscarEmSegundoPlano(rascunho))
				.thenReturn(CompletableFuture.completedFuture(Optional.of("url-da-capa")));
		when(obterSumario.buscarEmSegundoPlano(rascunho)).thenReturn(CompletableFuture.completedFuture("Sumário"));

		Complementos complementos = useCase.executar(rascunho);

		assertThat(complementos.imagem()).isEqualTo("url-da-capa");
		assertThat(complementos.sumario()).isEqualTo("Sumário");
		assertThat(complementos.historias()).containsEntry("machado de assis", "História");
		assertThat(complementos.falhas()).isEmpty();
	}

	@Test
	void capaNaoEncontradaNaoEFalha() {
		when(obterCapa.buscarEmSegundoPlano(rascunho)).thenReturn(CompletableFuture.completedFuture(Optional.empty()));
		when(obterSumario.buscarEmSegundoPlano(rascunho)).thenReturn(CompletableFuture.completedFuture("Sumário"));

		Complementos complementos = useCase.executar(rascunho);

		assertThat(complementos.imagem()).isNull();
		assertThat(complementos.falhas()).isEmpty();
	}

	@Test
	void umaFalhaNaoImpedeAsOutrasBuscasEFicaDescritaNasFalhas() {
		when(obterCapa.buscarEmSegundoPlano(rascunho))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("MCP fora do ar")));
		when(obterSumario.buscarEmSegundoPlano(rascunho))
				.thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Cota esgotada")));

		Complementos complementos = useCase.executar(rascunho);

		assertThat(complementos.imagem()).isNull();
		assertThat(complementos.sumario()).isNull();
		assertThat(complementos.historias()).containsEntry("machado de assis", "História");
		assertThat(complementos.falhas()).containsExactly("a imagem (MCP fora do ar)", "o sumário (Cota esgotada)");
	}

	@Test
	void falhaAoIniciarUmaBuscaTambemViraFalha() {
		when(obterCapa.buscarEmSegundoPlano(any())).thenThrow(new IllegalArgumentException("O livro precisa ter um título"));
		when(obterSumario.buscarEmSegundoPlano(rascunho)).thenReturn(CompletableFuture.completedFuture("Sumário"));

		Complementos complementos = useCase.executar(rascunho);

		assertThat(complementos.sumario()).isEqualTo("Sumário");
		assertThat(complementos.falhas()).containsExactly("a imagem (O livro precisa ter um título)");
	}
}