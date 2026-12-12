package com.guilhermemarx14.biblioteca_pessoal_2.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.NoSuchElementException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorHistoriaRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.AutorRepository;
import com.guilhermemarx14.biblioteca_pessoal_2.repository.LivroRepository;

class AutorServiceTest {

	private AutorRepository autorRepository;
	private AutorHistoriaRepository historiaRepository;
	private AutorService service;

	@BeforeEach
	void setUp() {
		autorRepository = mock(AutorRepository.class);
		historiaRepository = mock(AutorHistoriaRepository.class);
		service = new AutorService(autorRepository, mock(LivroRepository.class), historiaRepository);
	}

	private static Autor autor(Long id, String nome) {
		Autor autor = new Autor(nome);
		autor.setId(id);
		return autor;
	}

	@Test
	void possuiHistoriaPorNomeSoQuandoOAutorExisteETemHistoria() {
		when(autorRepository.findByNomeAutor("Machado")).thenReturn(Optional.of(autor(1L, "Machado")));
		when(historiaRepository.existsById(1L)).thenReturn(true);
		when(autorRepository.findByNomeAutor("Clarice")).thenReturn(Optional.of(autor(2L, "Clarice")));
		when(autorRepository.findByNomeAutor("Novo")).thenReturn(Optional.empty());

		assertThat(service.possuiHistoriaPorNome(" Machado ")).isTrue();
		assertThat(service.possuiHistoriaPorNome("Clarice")).isFalse();
		assertThat(service.possuiHistoriaPorNome("Novo")).isFalse();
	}

	@Test
	void validarAtualizacaoRecusaNomeDeOutroAutorEAutorInexistente() {
		when(autorRepository.findById(1L)).thenReturn(Optional.of(autor(1L, "Machado")));
		when(autorRepository.findByNomeAutor("Clarice")).thenReturn(Optional.of(autor(2L, "Clarice")));
		when(autorRepository.findById(9L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.validarAtualizacao(1L, "Clarice"))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> service.validarAtualizacao(9L, "Qualquer")).isInstanceOf(NoSuchElementException.class);
		assertThatThrownBy(() -> service.validarAtualizacao(1L, " ")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void trocarONomeApagaAHistoriaDoNomeAntigo() {
		Autor machado = autor(1L, "Machado");
		when(autorRepository.findById(1L)).thenReturn(Optional.of(machado));
		when(autorRepository.findByNomeAutor("Machado de Assis")).thenReturn(Optional.empty());

		service.atualizar(1L, "Machado de Assis");

		verify(historiaRepository).deleteById(1L);
		assertThat(machado.getNomeAutor()).isEqualTo("Machado de Assis");
	}

	@Test
	void trocarSoMaiusculasEMinusculasMantemAHistoria() {
		Autor machado = autor(1L, "machado de assis");
		when(autorRepository.findById(1L)).thenReturn(Optional.of(machado));
		when(autorRepository.findByNomeAutor("Machado de Assis")).thenReturn(Optional.of(machado));

		service.atualizar(1L, "Machado de Assis");

		verify(historiaRepository, never()).deleteById(1L);
		assertThat(machado.getNomeAutor()).isEqualTo("Machado de Assis");
	}
}