package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.guilhermemarx14.biblioteca_pessoal_2.model.Autor;
import com.guilhermemarx14.biblioteca_pessoal_2.service.AutorService;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase;
import com.guilhermemarx14.biblioteca_pessoal_2.usecase.PreencherHistoriaAutoresUseCase.Obtidas;

@Controller
@RequestMapping("/autores")
public class AutorController {

	private final AutorService autorService;
	private final PreencherHistoriaAutoresUseCase preencherHistoriaAutores;

	public AutorController(AutorService autorService, PreencherHistoriaAutoresUseCase preencherHistoriaAutores) {
		this.autorService = autorService;
		this.preencherHistoriaAutores = preencherHistoriaAutores;
	}

	@GetMapping
	public String listar(Model model) {
		model.addAttribute("autores", autorService.listar());
		return "autores/lista";
	}

	@PostMapping
	public String cadastrar(@RequestParam String nomeAutor, RedirectAttributes redirect) {
		try {
			String nome = autorService.validarNome(nomeAutor);
			// Busca a história ANTES de gravar; o autor só é salvo com ela pronta
			Obtidas obtidas = preencherHistoriaAutores.iniciar(List.of(nome)).concluir();
			Autor autor = autorService.cadastrar(nome);
			preencherHistoriaAutores.gravar(List.of(autor), obtidas.historias());
			redirect.addFlashAttribute("sucesso", "Autor cadastrado");
			avisarSeNecessario(redirect, obtidas);
		} catch (IllegalArgumentException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/autores";
	}
	@GetMapping("/{id}")
	public String detalhar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			model.addAttribute("autor", autorService.buscar(id));
			model.addAttribute("historia", autorService.buscarHistoria(id).orElse(null));
			return "autores/detalhe";
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/autores";
		}
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			model.addAttribute("autor", autorService.buscar(id));
			return "autores/form";
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/autores";
		}
	}

	@PostMapping("/{id}")
	public String atualizar(@PathVariable Long id, @RequestParam String nomeAutor, RedirectAttributes redirect) {
		try {
			String nome = autorService.validarAtualizacao(id, nomeAutor);
			// Busca a história ANTES de gravar. Com o mesmo nome e a história já gravada, nada é buscado
			Obtidas obtidas = preencherHistoriaAutores.iniciar(List.of(nome)).concluir();
			Autor autor = autorService.atualizar(id, nome);
			preencherHistoriaAutores.gravar(List.of(autor), obtidas.historias());
			redirect.addFlashAttribute("sucesso", "Autor atualizado");
			avisarSeNecessario(redirect, obtidas);
		} catch (NoSuchElementException | IllegalArgumentException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/autores";
	}
	@PostMapping("/{id}/excluir")
	public String excluir(@PathVariable Long id, RedirectAttributes redirect) {
		try {
			autorService.excluir(id);
			redirect.addFlashAttribute("sucesso", "Autor excluído");
		} catch (NoSuchElementException | IllegalStateException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/autores";
	}

	// O autor é gravado mesmo que a busca falhe (ex.: cota do Gemini esgotada); a falha vira um aviso
	private void avisarSeNecessario(RedirectAttributes redirect, Obtidas obtidas) {
		if (!obtidas.falhas().isEmpty()) {
			redirect.addFlashAttribute("aviso", "Autor salvo, mas não foi possível obter "
					+ String.join(" e ", obtidas.falhas()) + ". Ela será buscada novamente no próximo salvamento.");
		}
	}
}