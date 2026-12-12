package com.guilhermemarx14.biblioteca_pessoal_2.service;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.AutorHistoria;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorHistoriaRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

@Service
@Transactional
public class AutorService {

	private final AutorRepository autorRepository;
	private final LivroRepository livroRepository;
	private final AutorHistoriaRepository autorHistoriaRepository;

	public AutorService(AutorRepository autorRepository, LivroRepository livroRepository,
			AutorHistoriaRepository autorHistoriaRepository) {
		this.autorRepository = autorRepository;
		this.livroRepository = livroRepository;
		this.autorHistoriaRepository = autorHistoriaRepository;
	}

	@Transactional(readOnly = true)
	public boolean possuiHistoria(Long idAutor) {
		return autorHistoriaRepository.existsById(idAutor);
	}

	/** Diz se já existe um autor com esse nome (ignorando maiúsculas) e ele já tem história gravada. */
	@Transactional(readOnly = true)
	public boolean possuiHistoriaPorNome(String nomeAutor) {
		return autorRepository.findByNomeAutor(nomeAutor.strip())
				.map(autor -> autorHistoriaRepository.existsById(autor.getId())).orElse(false);
	}

	@Transactional(readOnly = true)
	public Optional<String> buscarHistoria(Long idAutor) {
		return autorHistoriaRepository.findById(idAutor).map(AutorHistoria::getHistoria);
	}

	public void salvarHistoria(Long idAutor, String historia) {
		autorHistoriaRepository.save(new AutorHistoria(idAutor, historia));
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

	/** Valida a atualização antes das buscas demoradas; devolve o nome já sem espaços nas pontas. */
	@Transactional(readOnly = true)
	public String validarAtualizacao(Long id, String nomeAutor) {
		String nome = validarNome(nomeAutor);
		buscar(id);
		autorRepository.findByNomeAutor(nome).filter(outro -> !outro.getId().equals(id)).ifPresent(outro -> {
			throw new IllegalArgumentException("Já existe um autor com o nome: " + nome);
		});
		return nome;
	}

	public Autor atualizar(Long id, String nomeAutor) {
		String nome = validarAtualizacao(id, nomeAutor);
		Autor autor = buscar(id);
		// A história descreve o autor com o nome antigo; será gerada de novo. Trocar só maiúsculas/minúsculas
		// mantém o mesmo autor e a mesma história
		if (!nome.equalsIgnoreCase(autor.getNomeAutor())) {
			autorHistoriaRepository.deleteById(id);
		}
		autor.setNomeAutor(nome);
		return autor;
	}

	public void excluir(Long id) {
		Autor autor = buscar(id);
		if (livroRepository.existsByAutoresId(id)) {
			throw new IllegalStateException("Autor vinculado a livros não pode ser excluído: " + id);
		}
		autorHistoriaRepository.deleteById(id);
		autorRepository.delete(autor);
	}

	/** Devolve o nome sem espaços nas pontas; recusa nome vazio. */
	public String validarNome(String nomeAutor) {
		if (nomeAutor == null || nomeAutor.isBlank()) {
			throw new IllegalArgumentException("O nome do autor é obrigatório");
		}
		return nomeAutor.strip();
	}
}
