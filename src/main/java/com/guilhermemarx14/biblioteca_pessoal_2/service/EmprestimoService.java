package com.guilhermemarx14.biblioteca_pessoal_2.service;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Emprestimo;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.EmprestimoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

@Service
@Transactional
public class EmprestimoService {

	private final EmprestimoRepository emprestimoRepository;
	private final LivroRepository livroRepository;

	public EmprestimoService(EmprestimoRepository emprestimoRepository, LivroRepository livroRepository) {
		this.emprestimoRepository = emprestimoRepository;
		this.livroRepository = livroRepository;
	}

	@Transactional(readOnly = true)
	public List<Emprestimo> listar() {
		return emprestimoRepository.findAllByOrderByDataEmprestimoDesc();
	}

	@Transactional(readOnly = true)
	public List<Emprestimo> listarPorLivro(Long idLivro) {
		return emprestimoRepository.findByLivroIdOrderByDataEmprestimoDesc(idLivro);
	}

	@Transactional(readOnly = true)
	public Emprestimo buscar(Long id) {
		return emprestimoRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Empréstimo não encontrado: " + id));
	}

	// Sem data informada, usa a data de hoje
	public Emprestimo registrar(Long idLivro, String nomePessoa, LocalDate dataEmprestimo) {
		Emprestimo emprestimo = new Emprestimo();
		emprestimo.setLivro(buscarLivro(idLivro));
		emprestimo.setNomePessoa(validarNome(nomePessoa));
		emprestimo.setDataEmprestimo(dataEmprestimo != null ? dataEmprestimo : LocalDate.now());
		return emprestimoRepository.save(emprestimo);
	}

	public Emprestimo atualizar(Long id, Long idLivro, String nomePessoa, LocalDate dataEmprestimo) {
		Emprestimo emprestimo = buscar(id);
		emprestimo.setLivro(buscarLivro(idLivro));
		emprestimo.setNomePessoa(validarNome(nomePessoa));
		emprestimo.setDataEmprestimo(dataEmprestimo != null ? dataEmprestimo : emprestimo.getDataEmprestimo());
		return emprestimo;
	}

	public void excluir(Long id) {
		emprestimoRepository.delete(buscar(id));
	}

	private Livro buscarLivro(Long idLivro) {
		if (idLivro == null) {
			throw new IllegalArgumentException("O livro é obrigatório");
		}
		return livroRepository.findById(idLivro)
				.orElseThrow(() -> new NoSuchElementException("Livro não encontrado: " + idLivro));
	}

	private String validarNome(String nomePessoa) {
		if (nomePessoa == null || nomePessoa.isBlank()) {
			throw new IllegalArgumentException("O nome da pessoa é obrigatório");
		}
		return nomePessoa.strip();
	}
}
