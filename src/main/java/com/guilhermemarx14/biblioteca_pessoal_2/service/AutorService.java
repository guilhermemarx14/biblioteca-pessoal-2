package com.guilhermemarx14.biblioteca_pessoal_2.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

@Service
@Transactional
public class AutorService {

	private final AutorRepository autorRepository;
	private final LivroRepository livroRepository;

	public AutorService(AutorRepository autorRepository, LivroRepository livroRepository) {
		this.autorRepository = autorRepository;
		this.livroRepository = livroRepository;
	}

	@Transactional(readOnly = true)
	public List<Autor> listar() {
		return autorRepository.findAll(Sort.by("nomeAutor"));
	}

	@Transactional(readOnly = true)
	public Autor buscar(Long id) {
		return autorRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Autor não encontrado: " + id));
	}

	// Se o autor já existir, retorna o existente
	public Autor cadastrar(String nomeAutor) {
		String nome = validarNome(nomeAutor);
		return autorRepository.findByNomeAutor(nome).orElseGet(() -> autorRepository.save(new Autor(nome)));
	}

	public Autor atualizar(Long id, String nomeAutor) {
		String nome = validarNome(nomeAutor);
		Autor autor = buscar(id);
		autorRepository.findByNomeAutor(nome).filter(outro -> !outro.getId().equals(id)).ifPresent(outro -> {
			throw new IllegalArgumentException("Já existe um autor com o nome: " + nome);
		});
		autor.setNomeAutor(nome);
		return autor;
	}

	public void excluir(Long id) {
		Autor autor = buscar(id);
		if (livroRepository.existsByAutoresId(id)) {
			throw new IllegalStateException("Autor vinculado a livros não pode ser excluído: " + id);
		}
		autorRepository.delete(autor);
	}

	private String validarNome(String nomeAutor) {
		if (nomeAutor == null || nomeAutor.isBlank()) {
			throw new IllegalArgumentException("O nome do autor é obrigatório");
		}
		return nomeAutor.strip();
	}
}
