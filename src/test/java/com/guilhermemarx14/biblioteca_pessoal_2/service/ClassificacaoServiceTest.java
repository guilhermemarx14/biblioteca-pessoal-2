package com.guilhermemarx14.biblioteca_pessoal_2.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Classificacao;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.ClassificacaoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

class ClassificacaoServiceTest {

	private ClassificacaoRepository classificacaoRepository;
	private LivroRepository livroRepository;
	private ClassificacaoService service;

	@BeforeEach
	void setUp() {
		classificacaoRepository = mock(ClassificacaoRepository.class);
		livroRepository = mock(LivroRepository.class);
		service = new ClassificacaoService(classificacaoRepository, livroRepository);
		when(classificacaoRepository.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
	}

	private static Classificacao classificacao(Long id, String nome) {
		Classificacao classificacao = new Classificacao(nome);
		classificacao.setId(id);
		return classificacao;
	}

	@Test
	void listarDelegaAoRepositorio() {
		List<Classificacao> classificacoes = List.of(classificacao(1L, "Fantasia"));
		when(classificacaoRepository.findAllByOrderByClassificacaoAsc()).thenReturn(classificacoes);

		assertThat(service.listar()).isSameAs(classificacoes);
	}

	@Test
	void buscarRetornaClassificacaoOuInformaQuandoNaoExiste() {
		Classificacao fantasia = classificacao(1L, "Fantasia");
		when(classificacaoRepository.findById(1L)).thenReturn(Optional.of(fantasia));
		when(classificacaoRepository.findById(9L)).thenReturn(Optional.empty());

		assertThat(service.buscar(1L)).isSameAs(fantasia);
		assertThatThrownBy(() -> service.buscar(9L)).isInstanceOf(NoSuchElementException.class)
				.hasMessageContaining("9");
	}

	@Test
	void cadastrarReutilizaClassificacaoExistente() {
		Classificacao fantasia = classificacao(1L, "Fantasia");
		when(classificacaoRepository.findByClassificacao("Fantasia")).thenReturn(Optional.of(fantasia));

		assertThat(service.cadastrar(" Fantasia ")).isSameAs(fantasia);
		verify(classificacaoRepository, never()).save(any());
	}

	@Test
	void cadastrarCriaClassificacaoComNomeSemEspacosNasPontas() {
		when(classificacaoRepository.findByClassificacao("Fantasia")).thenReturn(Optional.empty());

		Classificacao criada = service.cadastrar(" Fantasia ");

		assertThat(criada.getClassificacao()).isEqualTo("Fantasia");
		verify(classificacaoRepository).save(any(Classificacao.class));
	}

	@Test
	void cadastrarRecusaNomeEmBrancoAntesDeConsultarRepositorio() {
		assertThatThrownBy(() -> service.cadastrar("  ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.cadastrar(null)).isInstanceOf(IllegalArgumentException.class);

		verify(classificacaoRepository, never()).findByClassificacao(any());
	}

	@Test
	void atualizarNormalizaONomeERecusaDuplicidade() {
		Classificacao atual = classificacao(1L, "Fantasia");
		when(classificacaoRepository.findById(1L)).thenReturn(Optional.of(atual));
		when(classificacaoRepository.findByClassificacao("Ficção")).thenReturn(Optional.empty());
		when(classificacaoRepository.findByClassificacao("Romance"))
				.thenReturn(Optional.of(classificacao(2L, "Romance")));

		assertThat(service.atualizar(1L, " Ficção ")).isSameAs(atual);
		assertThat(atual.getClassificacao()).isEqualTo("Ficção");
		assertThatThrownBy(() -> service.atualizar(1L, "Romance")).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Romance");
	}

	@Test
	void atualizarPermiteManterONomeDaPropriaClassificacao() {
		Classificacao atual = classificacao(1L, "Fantasia");
		when(classificacaoRepository.findById(1L)).thenReturn(Optional.of(atual));
		when(classificacaoRepository.findByClassificacao("Fantasia")).thenReturn(Optional.of(atual));

		assertThat(service.atualizar(1L, "Fantasia")).isSameAs(atual);
	}

	@Test
	void excluirRemoveClassificacaoSemLivrosVinculados() {
		Classificacao fantasia = classificacao(1L, "Fantasia");
		when(classificacaoRepository.findById(1L)).thenReturn(Optional.of(fantasia));
		when(livroRepository.existsByClassificacoesId(1L)).thenReturn(false);

		service.excluir(1L);

		verify(classificacaoRepository).delete(fantasia);
	}

	@Test
	void excluirRecusaClassificacaoVinculadaAUmLivro() {
		when(classificacaoRepository.findById(1L)).thenReturn(Optional.of(classificacao(1L, "Fantasia")));
		when(livroRepository.existsByClassificacoesId(1L)).thenReturn(true);

		assertThatThrownBy(() -> service.excluir(1L)).isInstanceOf(IllegalStateException.class);

		verify(classificacaoRepository, never()).delete(any(Classificacao.class));
	}
}
