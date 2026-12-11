package com.guilhermemarx14.biblioteca_pessoal_2.model;

import java.time.LocalDate;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

// O SQLite não possui tipo de data; a data é gravada como texto ISO (yyyy-MM-dd)
@Converter
public class LocalDateTextConverter implements AttributeConverter<LocalDate, String> {

	@Override
	public String convertToDatabaseColumn(LocalDate data) {
		return data == null ? null : data.toString();
	}

	@Override
	public LocalDate convertToEntityAttribute(String texto) {
		return texto == null ? null : LocalDate.parse(texto);
	}
}
