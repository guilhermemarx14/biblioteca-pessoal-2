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

import com.guilhermemarx14.biblioteca_pessoal_2.form.EmprestimoForm;
import com.guilhermemarx14.biblioteca_pessoal_2.service.EmprestimoService;
import com.guilhermemarx14.biblioteca_pessoal_2.service.LivroService;

@Controller
@RequestMapping("/emprestimos")
public class EmprestimoController {

	private final EmprestimoService emprestimoService;
	private final LivroService livroService;

	public EmprestimoController(EmprestimoService emprestimoService, LivroService livroService) {
		this.emprestimoService = emprestimoService;
		this.livroService = livroService;
	}

	@GetMapping
	public String listar(Model model) {
		model.addAttribute("emprestimos", emprestimoService.listar());
		return "emprestimos/lista";
	}

	@GetMapping("/novo")
	public String novo(Model model) {
		return formulario(model, new EmprestimoForm(), "Novo empréstimo", "/emprestimos");
	}

	@PostMapping
	public String registrar(@ModelAttribute("form") EmprestimoForm form, Model model, RedirectAttributes redirect) {
		try {
			emprestimoService.registrar(form.getIdLivro(), form.getNomePessoa(), form.getDataEmprestimo());
		} catch (NoSuchElementException | IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Novo empréstimo", "/emprestimos");
		}
		redirect.addFlashAttribute("sucesso", "Empréstimo registrado");
		return "redirect:/emprestimos";
	}

	@GetMapping("/{id}/editar")
	public String editar(@PathVariable Long id, Model model, RedirectAttributes redirect) {
		try {
			return formulario(model, EmprestimoForm.de(emprestimoService.buscar(id)), "Editar empréstimo",
					"/emprestimos/" + id);
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
			return "redirect:/emprestimos";
		}
	}

	@PostMapping("/{id}")
	public String atualizar(@PathVariable Long id, @ModelAttribute("form") EmprestimoForm form, Model model,
			RedirectAttributes redirect) {
		try {
			emprestimoService.atualizar(id, form.getIdLivro(), form.getNomePessoa(), form.getDataEmprestimo());
		} catch (NoSuchElementException | IllegalArgumentException e) {
			model.addAttribute("erro", e.getMessage());
			return formulario(model, form, "Editar empréstimo", "/emprestimos/" + id);
		}
		redirect.addFlashAttribute("sucesso", "Empréstimo atualizado");
		return "redirect:/emprestimos";
	}

	// Excluir o empréstimo equivale a registrar a devolução
	@PostMapping("/{id}/excluir")
	public String excluir(@PathVariable Long id, RedirectAttributes redirect) {
		try {
			emprestimoService.excluir(id);
			redirect.addFlashAttribute("sucesso", "Devolução registrada");
		} catch (NoSuchElementException e) {
			redirect.addFlashAttribute("erro", e.getMessage());
		}
		return "redirect:/emprestimos";
	}

	private String formulario(Model model, EmprestimoForm form, String titulo, String acao) {
		model.addAttribute("form", form);
		model.addAttribute("livros", livroService.listar());
		model.addAttribute("tituloPagina", titulo);
		model.addAttribute("acao", acao);
		return "emprestimos/form";
	}
}
