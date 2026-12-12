package com.guilhermemarx14.biblioteca_pessoal_2;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class Utils {

    /**
     * Deixa a primeira letra de cada palavra maiúscula e o resto minúsculo ("gUIlherme MARX" vira "Guilherme Marx").
     * Palavras são separadas por espaços, tabulações ou quebras de linha, que são mantidos como estão. Aceita
     * qualquer entrada: nulo volta nulo, e texto vazio volta vazio.
     */
    public static String capitalizarPalavras(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }

        StringBuilder resultado = new StringBuilder(texto.length());
        boolean inicioDePalavra = true;
        for (int i = 0; i < texto.length();) {
            int caractere = texto.codePointAt(i);
            i += Character.charCount(caractere);
            if (Character.isWhitespace(caractere) || Character.isSpaceChar(caractere)) {
                resultado.appendCodePoint(caractere);
                inicioDePalavra = true;
            } else if (inicioDePalavra) {
                resultado.appendCodePoint(Character.toTitleCase(caractere));
                inicioDePalavra = false;
            } else {
                resultado.appendCodePoint(Character.toLowerCase(caractere));
            }
        }
        return resultado.toString();
    }
}
