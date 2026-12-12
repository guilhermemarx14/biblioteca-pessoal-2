package com.guilhermemarx14.biblioteca_pessoal_2;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UtilsTest {

	@Test
	void primeiraLetraDeCadaPalavraMaiusculaEORestoMinusculo() {
		assertThat(Utils.capitalizarPalavras("machado de assis")).isEqualTo("Machado De Assis");
		assertThat(Utils.capitalizarPalavras("MACHADO DE ASSIS")).isEqualTo("Machado De Assis");
		assertThat(Utils.capitalizarPalavras("mAcHaDo dE aSsIs")).isEqualTo("Machado De Assis");
		assertThat(Utils.capitalizarPalavras("Dom Casmurro")).isEqualTo("Dom Casmurro");
	}

	@Test
	void trataAcentosELetrasDeOutrosIdiomas() {
		assertThat(Utils.capitalizarPalavras("aluísio azevedo")).isEqualTo("Aluísio Azevedo");
		assertThat(Utils.capitalizarPalavras("ÉLIO GASPARI")).isEqualTo("Élio Gaspari");
		assertThat(Utils.capitalizarPalavras("çÃo josé")).isEqualTo("Ção José");
		assertThat(Utils.capitalizarPalavras("müller")).isEqualTo("Müller");
	}

	@Test
	void mantemOsEspacosComoEstao() {
		assertThat(Utils.capitalizarPalavras("  machado   de\tassis\n")).isEqualTo("  Machado   De\tAssis\n");
		assertThat(Utils.capitalizarPalavras("a\u00A0b")).isEqualTo("A\u00A0B");
	}

	@Test
	void aceitaQualquerEntrada() {
		assertThat(Utils.capitalizarPalavras(null)).isNull();
		assertThat(Utils.capitalizarPalavras("")).isEmpty();
		assertThat(Utils.capitalizarPalavras("   ")).isEqualTo("   ");
		assertThat(Utils.capitalizarPalavras("a")).isEqualTo("A");
		assertThat(Utils.capitalizarPalavras("123 abc 4d")).isEqualTo("123 Abc 4d");
		assertThat(Utils.capitalizarPalavras("--- ok!")).isEqualTo("--- Ok!");
	}

	@Test
	void naoQuebraCaracteresForaDoBasicoDoUnicode() {
		assertThat(Utils.capitalizarPalavras("😀 emoji")).isEqualTo("😀 Emoji");
		assertThat(Utils.capitalizarPalavras("\uD801\uDC28bc")).isEqualTo("\uD801\uDC00bc");
	}
}
