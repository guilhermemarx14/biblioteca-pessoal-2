package com.guilhermemarx14.biblioteca_pessoal_2.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Emprestimo;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.EmprestimoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

class EmprestimoServiceTest {

	private EmprestimoRepository emprestimoRepository;
	private LivroRepository livroRepository;
	private EmprestimoService service;

	@BeforeEach
	void setUp() {
		emprestimoRepository = mock(EmprestimoRepository.class);
		livroRepository = mock(LivroRepository.class);
		service = new EmprestimoService(emprestimoRepository, livroRepository);
		when(emprestimoRepository.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
	}

	private static Emprestimo emprestimo(Long id, Livro livro, String nome, LocalDate data) {
		Emprestimo emprestimo = new Emprestimo();
		emprestimo.setId(id);
		emprestimo.setLivro(livro);
		emprestimo.setNomePessoa(nome);
		emprestimo.setDataEmprestimo(data);
		return emprestimo;
	}

	private static Livro livro(Long id) {
		Livro livro = new Livro();
		livro.setId(id);
		return livro;
	}

	@Test
	void listarEListarPorLivroDeleGamAoRepositorio() {
		List<Emprestimo> emprestimos = List.of(emprestimo(1L, livro(2L), "Ana", LocalDate.of(2025, 1, 1)));
		when(emprestimoRepository.findAllByOrderByDataEmprestimoDesc()).thenReturn(emprestimos);
		when(emprestimoRepository.findByLivroIdOrderByDataEmprestimoDesc(2L)).thenReturn(emprestimos);

		assertThat(service.listar()).isSameAs(emprestimos);
		assertThat(service.listarPorLivro(2L)).isSameAs(emprestimos);
	}

	@Test
	void buscarRetornaEmprestimoOuInformaQuandoNaoExiste() {
		Emprestimo esperado = emprestimo(1L, livro(2L), "Ana", LocalDate.now());
		when(emprestimoRepository.findById(1L)).thenReturn(Optional.of(esperado));
		when(emprestimoRepository.findById(9L)).thenReturn(Optional.empty());

		assertThat(service.buscar(1L)).isSameAs(esperado);
		assertThatThrownBy(() -> service.buscar(9L)).isInstanceOf(NoSuchElementException.class)
				.hasMessageContaining("9");
	}

	@Test
	void registrarAssociaLivroNormalizaNomeEUsaDataInformada() {
		Livro livro = livro(2L);
		LocalDate data = LocalDate.of(2025, 2, 3);
		when(livroRepository.findById(2L)).thenReturn(Optional.of(livro));

		Emprestimo salvo = service.registrar(2L, " Ana ", data);

		assertThat(salvo.getLivro()).isSameAs(livro);
		assertThat(salvo.getNomePessoa()).isEqualTo("Ana");
		assertThat(salvo.getDataEmprestimo()).isEqualTo(data);
		verify(emprestimoRepository).save(salvo);
	}

	@Test
	void registrarUsaDataAtualQuandoDataNaoInformada() {
		when(livroRepository.findById(2L)).thenReturn(Optional.of(livro(2L)));
		LocalDate antes = LocalDate.now();

		Emprestimo salvo = service.registrar(2L, "Ana", null);

		assertThat(salvo.getDataEmprestimo()).isBetween(antes, LocalDate.now());
	}

	@Test
	void registrarRecusaLivroOuNomeInvalidos() {
		when(livroRepository.findById(2L)).thenReturn(Optional.of(livro(2L)));
		when(livroRepository.findById(9L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.registrar(null, "Ana", null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.registrar(9L, "Ana", null)).isInstanceOf(NoSuchElementException.class);
		assertThatThrownBy(() -> service.registrar(2L, " ", null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.registrar(2L, null, null)).isInstanceOf(IllegalArgumentException.class);

		verify(emprestimoRepository, never()).save(any());
	}

	@Test
	void atualizarAlteraLivroNomeEDataInformados() {
		LocalDate dataAntiga = LocalDate.of(2025, 1, 1);
		LocalDate dataNova = LocalDate.of(2025, 3, 4);
		Livro livroNovo = livro(3L);
		Emprestimo atual = emprestimo(1L, livro(2L), "Ana", dataAntiga);
		when(emprestimoRepository.findById(1L)).thenReturn(Optional.of(atual));
		when(livroRepository.findById(3L)).thenReturn(Optional.of(livroNovo));

		Emprestimo atualizado = service.atualizar(1L, 3L, " Bia ", dataNova);

		assertThat(atualizado).isSameAs(atual);
		assertThat(atualizado.getLivro()).isSameAs(livroNovo);
		assertThat(atualizado.getNomePessoa()).isEqualTo("Bia");
		assertThat(atualizado.getDataEmprestimo()).isEqualTo(dataNova);
		verify(emprestimoRepository, never()).save(any());
	}

	@Test
	void atualizarMantemDataQuandoNaoInformada() {
		LocalDate data = LocalDate.of(2025, 1, 1);
		Emprestimo atual = emprestimo(1L, livro(2L), "Ana", data);
		when(emprestimoRepository.findById(1L)).thenReturn(Optional.of(atual));
		when(livroRepository.findById(2L)).thenReturn(Optional.of(atual.getLivro()));

		service.atualizar(1L, 2L, "Ana", null);

		assertThat(atual.getDataEmprestimo()).isEqualTo(data);
	}

	@Test
	void excluirRemoveEmprestimoEncontrado() {
		Emprestimo atual = emprestimo(1L, livro(2L), "Ana", LocalDate.now());
		when(emprestimoRepository.findById(1L)).thenReturn(Optional.of(atual));

		service.excluir(1L);

		verify(emprestimoRepository).delete(atual);
	}

	@Test
	void excluirEmprestimoInexistenteInformaErro() {
		when(emprestimoRepository.findById(9L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.excluir(9L)).isInstanceOf(NoSuchElementException.class);
		verify(emprestimoRepository, never()).delete(any(Emprestimo.class));
	}
}
