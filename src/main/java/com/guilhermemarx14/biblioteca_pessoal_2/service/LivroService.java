package com.guilhermemarx14.biblioteca_pessoal_2.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Classificacao;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.ClassificacaoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.EmprestimoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

@Service
@Transactional
public class LivroService {

	private final LivroRepository livroRepository;
	private final AutorRepository autorRepository;
	private final ClassificacaoRepository classificacaoRepository;
	private final EmprestimoRepository emprestimoRepository;

	public LivroService(LivroRepository livroRepository, AutorRepository autorRepository,
			ClassificacaoRepository classificacaoRepository, EmprestimoRepository emprestimoRepository) {
		this.livroRepository = livroRepository;
		this.autorRepository = autorRepository;
		this.classificacaoRepository = classificacaoRepository;
		this.emprestimoRepository = emprestimoRepository;
	}

	@Transactional(readOnly = true)
	public List<Livro> listar() {
		return livroRepository.findAllByOrderByTituloAsc();
	}

	@Transactional(readOnly = true)
	public Livro buscar(Long id) {
		return livroRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Livro não encontrado: " + id));
	}

	/** Valida o cadastro antes das buscas demoradas, para não buscar à toa um livro que seria recusado. */
	@Transactional(readOnly = true)
	public void validarCadastro(Livro dados) {
		validar(dados);
		validarIsbnDisponivel(dados.getIsbn(), null);
	}

	/** Valida a atualização antes das buscas demoradas. */
	@Transactional(readOnly = true)
	public void validarAtualizacao(Long id, Livro dados) {
		buscar(id);
		validar(dados);
		validarIsbnDisponivel(dados.getIsbn(), id);
	}

	/**
	 * Livro ainda não gravado, com título, ISBN e autores do formulário, usado nas buscas de imagem, sumário e história
	 * antes de salvar. Em uma atualização que não mudou a identificação do livro, mantém a imagem e o sumário já
	 * gravados, que não precisam ser buscados de novo. Os dados devem já ter sido validados.
	 */
	@Transactional(readOnly = true)
	public Livro rascunho(Long id, Livro dados, Collection<String> nomesAutores) {
		Livro rascunho = new Livro();
		rascunho.setIsbn(dados.getIsbn());
		rascunho.setTitulo(dados.getTitulo());
		nomesDistintos(nomesAutores).forEach(nome -> rascunho.getAutores().add(new Autor(nome)));
		if (id != null) {
			Livro atual = buscar(id);
			if (!identificacaoMudou(atual, dados, nomesAutores)) {
				rascunho.setImagem(atual.getImagem());
				rascunho.setSumario(atual.getSumario());
			}
		}
		return rascunho;
	}

	/** Grava o livro com a imagem e o sumário que já vierem em {@code livro}. */
	public Livro cadastrar(Livro livro, Collection<String> nomesAutores, Collection<String> nomesClassificacoes) {
		validar(livro);
		validarIsbnDisponivel(livro.getIsbn(), null);
		livro.setId(null);
		livro.setAutores(resolverAutores(nomesAutores));
		livro.setClassificacoes(resolverClassificacoes(nomesClassificacoes));
		return livroRepository.save(livro);
	}

	/**
	 * Atualiza o livro. A imagem e o sumário de {@code dados}, quando informados, substituem os gravados; sem eles, são
	 * mantidos, a não ser que título, ISBN ou autores tenham mudado, caso em que descreveriam outro livro.
	 */
	public Livro atualizar(Long id, Livro dados, Collection<String> nomesAutores,
			Collection<String> nomesClassificacoes) {
		validar(dados);
		validarIsbnDisponivel(dados.getIsbn(), id);
		Livro livro = buscar(id);
		boolean mudouIdentificacao = identificacaoMudou(livro, dados, nomesAutores);
		String imagem = dados.getImagem() != null ? dados.getImagem() : mudouIdentificacao ? null : livro.getImagem();
		String sumario = dados.getSumario() != null ? dados.getSumario()
				: mudouIdentificacao ? null : livro.getSumario();
		livro.setIsbn(dados.getIsbn());
		livro.setTitulo(dados.getTitulo());
		livro.setLido(dados.isLido());
		livro.setQuantidade(dados.getQuantidade());
		livro.setAutores(resolverAutores(nomesAutores));
		livro.setClassificacoes(resolverClassificacoes(nomesClassificacoes));
		livro.setImagem(imagem);
		livro.setSumario(sumario);
		return livro;
	}

	public void salvarSumario(Long id, String sumario) {
		buscar(id).setSumario(sumario);
	}

	public void salvarImagem(Long id, String imagem) {
		buscar(id).setImagem(imagem);
	}

	private boolean identificacaoMudou(Livro livro, Livro dados, Collection<String> nomesAutores) {
		return !Objects.equals(livro.getIsbn(), dados.getIsbn())
				|| !Objects.equals(livro.getTitulo(), dados.getTitulo())
				|| !nomes(livro.getAutores()).equals(nomesLimpos(nomesAutores));
	}

	private Set<String> nomes(Collection<Autor> autores) {
		return autores.stream().map(autor -> autor.getNomeAutor().toLowerCase(Locale.ROOT))
				.collect(Collectors.toSet());
	}

	private Set<String> nomesLimpos(Collection<String> nomes) {
		return nomesDistintos(nomes).stream().map(nome -> nome.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
	}

	// Sem nomes em branco nem repetidos (ignorando maiúsculas), na ordem informada
	private List<String> nomesDistintos(Collection<String> nomes) {
		Map<String, String> distintos = new LinkedHashMap<>();
		if (nomes != null) {
			for (String nome : nomes) {
				if (nome != null && !nome.isBlank()) {
					distintos.putIfAbsent(nome.strip().toLowerCase(Locale.ROOT), nome.strip());
				}
			}
		}
		return List.copyOf(distintos.values());
	}

	public void excluir(Long id) {
		Livro livro = buscar(id);
		if (!emprestimoRepository.findByLivroIdOrderByDataEmprestimoDesc(id).isEmpty()) {
			throw new IllegalStateException("O livro possui empréstimos e não pode ser excluído");
		}
		livroRepository.delete(livro);
	}

	private void validarIsbnDisponivel(String isbn, Long idAtual) {
		livroRepository.findByIsbn(isbn.strip()).filter(outro -> !outro.getId().equals(idAtual)).ifPresent(outro -> {
			throw new IllegalArgumentException("Já existe um livro com este ISBN");
		});
	}

	private void validar(Livro livro) {
		if (livro.getIsbn() == null || livro.getIsbn().isBlank()) {
			throw new IllegalArgumentException("O ISBN é obrigatório");
		}
		if (livro.getTitulo() == null || livro.getTitulo().isBlank()) {
			throw new IllegalArgumentException("O título é obrigatório");
		}
		if (livro.getQuantidade() < 0) {
			throw new IllegalArgumentException("A quantidade não pode ser negativa");
		}
		livro.setIsbn(livro.getIsbn().strip());
		livro.setTitulo(livro.getTitulo().strip());
	}

	private Set<Autor> resolverAutores(Collection<String> nomes) {
		return resolver(nomes, autorRepository::findByNomeAutor, nome -> autorRepository.save(new Autor(nome)));
	}

	private Set<Classificacao> resolverClassificacoes(Collection<String> nomes) {
		return resolver(nomes, classificacaoRepository::findByClassificacao,
				nome -> classificacaoRepository.save(new Classificacao(nome)));
	}

	// Reaproveita o registro se já existir; senão cria. O resultado define o relacionamento do livro.
	private <T> Set<T> resolver(Collection<String> nomes, Function<String, Optional<T>> buscar,
			Function<String, T> criar) {
		Map<String, T> resolvidos = new LinkedHashMap<>();
		if (nomes == null) {
			return new LinkedHashSet<>();
		}
		for (String nome : nomes) {
			if (nome == null || nome.isBlank()) {
				continue;
			}
			String nomeLimpo = nome.strip();
			resolvidos.computeIfAbsent(nomeLimpo.toLowerCase(Locale.ROOT),
					chave -> buscar.apply(nomeLimpo).orElseGet(() -> criar.apply(nomeLimpo)));
		}
		return new LinkedHashSet<>(resolvidos.values());
	}
}
