package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import java.util.NoSuchElementException;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.guilhermemarx14.biblioteca_pessoal_2.service.AutorService;

@Controller
@RequestMapping("/autores")
public class AutorController {

	private final AutorService autorService;

	public AutorController(AutorService autorService) {
		this.autorService = autorService;
	}

	@GetMapping
	public String listar(Model model) {
		model.addAttribute("autores", autorService.listar());
		return "autores/lista";
	}

	@PostMapping
	public String cadastrar(@RequestParam String nomeAutor, RedirectAttributes redirect) {
		try {
			autorService.cadastrar(nomeAutor);
			redirect.addFlashAttribute("sucesso", "Autor cadastrado");
		} catch (IllegalArgumentException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/autores";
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
			autorService.atualizar(id, nomeAutor);
			redirect.addFlashAttribute("sucesso", "Autor atualizado");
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
}
