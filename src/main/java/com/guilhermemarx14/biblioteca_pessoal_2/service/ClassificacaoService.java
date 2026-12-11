package com.guilhermemarx14.biblioteca_pessoal_2.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Classificacao;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.ClassificacaoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

@Service
@Transactional
public class ClassificacaoService {

	private final ClassificacaoRepository classificacaoRepository;
	private final LivroRepository livroRepository;

	public ClassificacaoService(ClassificacaoRepository classificacaoRepository, LivroRepository livroRepository) {
		this.classificacaoRepository = classificacaoRepository;
		this.livroRepository = livroRepository;
	}

	@Transactional(readOnly = true)
	public List<Classificacao> listar() {
		return classificacaoRepository.findAllByOrderByClassificacaoAsc();
	}

	@Transactional(readOnly = true)
	public Classificacao buscar(Long id) {
		return classificacaoRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Classificação não encontrada: " + id));
	}

	// Se a classificação já existir, retorna a existente
	public Classificacao cadastrar(String classificacao) {
		String nome = validarNome(classificacao);
		return classificacaoRepository.findByClassificacao(nome)
				.orElseGet(() -> classificacaoRepository.save(new Classificacao(nome)));
	}

	public Classificacao atualizar(Long id, String classificacao) {
		String nome = validarNome(classificacao);
		Classificacao existente = buscar(id);
		classificacaoRepository.findByClassificacao(nome).filter(outra -> !outra.getId().equals(id))
				.ifPresent(outra -> {
					throw new IllegalArgumentException("Já existe uma classificação com o nome: " + nome);
				});
		existente.setClassificacao(nome);
		return existente;
	}

	public void excluir(Long id) {
		Classificacao classificacao = buscar(id);
		if (livroRepository.existsByClassificacoesId(id)) {
			throw new IllegalStateException("Classificação vinculada a livros não pode ser excluída: " + id);
		}
		classificacaoRepository.delete(classificacao);
	}

	private String validarNome(String classificacao) {
		if (classificacao == null || classificacao.isBlank()) {
			throw new IllegalArgumentException("A classificação é obrigatória");
		}
		return classificacao.strip();
	}
}
