package com.guilhermemarx14.biblioteca_pessoal_2.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.model.Livro;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.ClassificacaoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.EmprestimoRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

class LivroServiceTest {

	private LivroRepository livroRepository;
	private AutorRepository autorRepository;
	private LivroService service;

	@BeforeEach
	void setUp() {
		livroRepository = mock(LivroRepository.class);
		autorRepository = mock(AutorRepository.class);
		service = new LivroService(livroRepository, autorRepository, mock(ClassificacaoRepository.class),
				mock(EmprestimoRepository.class));
		when(livroRepository.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
		when(autorRepository.findByNomeAutor(anyString())).thenReturn(Optional.empty());
		when(autorRepository.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
	}

	private static Livro livroGravado() {
		Livro livro = new Livro();
		livro.setId(1L);
		livro.setIsbn("123");
		livro.setTitulo("Dom Casmurro");
		livro.getAutores().add(new Autor("Machado de Assis"));
		livro.setImagem("capa-gravada");
		livro.setSumario("sumário gravado");
		return livro;
	}

	private static Livro dados(String isbn, String titulo) {
		Livro dados = new Livro();
		dados.setIsbn(isbn);
		dados.setTitulo(titulo);
		return dados;
	}

	@Test
	void validarCadastroRecusaIsbnJaCadastrado() {
		when(livroRepository.findByIsbn("123")).thenReturn(Optional.of(livroGravado()));

		assertThatThrownBy(() -> service.validarCadastro(dados("123", "Outro")))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ISBN");
	}

	@Test
	void validarAtualizacaoAceitaOProprioIsbn() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));
		when(livroRepository.findByIsbn("123")).thenReturn(Optional.of(livroGravado()));

		service.validarAtualizacao(1L, dados("123", "Dom Casmurro"));
	}

	@Test
	void rascunhoDeCadastroTrazTituloIsbnEAutoresDistintosSemImagemNemSumario() {
		Livro rascunho = service.rascunho(null, dados("123", "Dom Casmurro"),
				List.of("Machado de Assis", " machado de assis ", " ", "Clarice"));

		assertThat(rascunho.getTitulo()).isEqualTo("Dom Casmurro");
		assertThat(rascunho.getIsbn()).isEqualTo("123");
		assertThat(rascunho.getAutores()).extracting(Autor::getNomeAutor).containsExactly("Machado de Assis", "Clarice");
		assertThat(rascunho.getImagem()).isNull();
		assertThat(rascunho.getSumario()).isNull();
	}

	@Test
	void rascunhoDeAtualizacaoSemMudarAIdentificacaoMantemImagemESumarioGravados() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));

		Livro rascunho = service.rascunho(1L, dados("123", "Dom Casmurro"), List.of("machado de assis"));

		assertThat(rascunho.getImagem()).isEqualTo("capa-gravada");
		assertThat(rascunho.getSumario()).isEqualTo("sumário gravado");
	}

	@Test
	void rascunhoDeAtualizacaoQueMudaOTituloDescartaImagemESumarioGravados() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));

		Livro rascunho = service.rascunho(1L, dados("123", "Esaú e Jacó"), List.of("Machado de Assis"));

		assertThat(rascunho.getImagem()).isNull();
		assertThat(rascunho.getSumario()).isNull();
	}

	@Test
	void cadastrarGravaOLivroComAImagemEOSumarioObtidos() {
		Livro livro = dados("123", "Dom Casmurro");
		livro.setImagem("capa");
		livro.setSumario("sumário");

		Livro salvo = service.cadastrar(livro, List.of("Machado de Assis"), List.of());

		assertThat(salvo.getImagem()).isEqualTo("capa");
		assertThat(salvo.getSumario()).isEqualTo("sumário");
		assertThat(salvo.getAutores()).extracting(Autor::getNomeAutor).containsExactly("Machado de Assis");
	}

	@Test
	void atualizarSubstituiImagemESumarioQuandoInformados() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));
		Livro novos = dados("123", "Esaú e Jacó");
		novos.setImagem("capa-nova");
		novos.setSumario("sumário novo");

		Livro livro = service.atualizar(1L, novos, List.of("Machado de Assis"), List.of());

		assertThat(livro.getImagem()).isEqualTo("capa-nova");
		assertThat(livro.getSumario()).isEqualTo("sumário novo");
	}

	@Test
	void atualizarMantemImagemESumarioSeIdentificacaoNaoMudouENadaFoiInformado() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));

		Livro livro = service.atualizar(1L, dados("123", "Dom Casmurro"), List.of("Machado de Assis"), List.of());

		assertThat(livro.getImagem()).isEqualTo("capa-gravada");
		assertThat(livro.getSumario()).isEqualTo("sumário gravado");
	}

	@Test
	void atualizarApagaImagemESumarioQuandoIdentificacaoMudouENadaFoiObtido() {
		when(livroRepository.findById(1L)).thenReturn(Optional.of(livroGravado()));

		Livro livro = service.atualizar(1L, dados("123", "Esaú e Jacó"), List.of("Machado de Assis"), List.of());

		assertThat(livro.getImagem()).isNull();
		assertThat(livro.getSumario()).isNull();
	}
}