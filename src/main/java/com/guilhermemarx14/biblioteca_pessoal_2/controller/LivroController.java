package com.guilhermemarx14.biblioteca_pessoal_2.controller;

import java.util.NoSuchElementException;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.guilhermemarx14.biblioteca_pessoal_2.form.LivroForm;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

@Controller
@RequestMapping("/livros")
public class LivroController {

	private final LivroService livroService;

	public LivroController(LivroService livroService) {
		this.livroService = livroService;
	}

	@GetMapping
	public String listar(Model model) {
		model.addAttribute("livros", livroService.listar());
		return "livros/lista";
	}

	@GetMapping("/novo")
	public String novo(Model model) {
		return formulario(model, new LivroForm(), "Novo livro", "/livros");
	}

	@PostMapping
	public String cadastrar(@ModelAttribute("form") LivroForm form, Model model, RedirectAttributes redirect) {
		try {
			livroService.cadastrar(form.paraLivro(), form.nomesAutores(), form.nomesClassificacoes());
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Novo livro", "/livros");
		}
		redirect.addFlashAttribute("sucesso", "Livro cadastrado");
		return "redirect:/livros";
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			return formulario(model, LivroForm.de(livroService.buscar(id)), "Editar livro", "/livros/" + id);
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		}
	}

	@PostMapping("/{id}")
	public String atualizar(@PathVariable Long id, @ModelAttribute("form") LivroForm form, Model model,
			RedirectAttributes redirect) {
		try {
			livroService.atualizar(id, form.paraLivro(), form.nomesAutores(), form.nomesClassificacoes());
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/livros";
		} catch (IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Editar livro", "/livros/" + id);
		}
		redirect.addFlashAttribute("sucesso", "Livro atualizado");
		return "redirect:/livros";
	}

	@PostMapping("/{id}/excluir")
	public String excluir(@PathVariable Long id, RedirectAttributes redirect) {
		try {
			livroService.excluir(id);
			redirect.addFlashAttribute("sucesso", "Livro excluído");
		} catch (NoSuchElementException | IllegalStateException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/livros";
	}

	private String formulario(Model model, LivroForm form, String titulo, String acao) {
		model.addAttribute("form", form);
		model.addAttribute("tituloPagina", titulo);
		model.addAttribute("acao", acao);
		return "livros/form";
	}
}
