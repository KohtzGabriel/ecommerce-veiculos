package br.unitins.tp2.service;

import br.unitins.tp2.exception.ResourceNotFoundException;
import br.unitins.tp2.model.Endereco;
import br.unitins.tp2.model.PessoaFisica;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class MinhaContaServiceImpl implements MinhaContaService {
    @Inject UsuarioRepository usuarios;
    @Inject EntityManager em;

    @Override @Transactional
    public Conta buscar(long usuarioId) { return resposta(pessoa(usuarioId)); }

    @Override @Transactional
    public Conta atualizar(long usuarioId, AtualizacaoConta entrada) {
        PessoaFisica pessoa = pessoa(usuarioId);
        pessoa.setNome(entrada.nome().strip());
        Endereco endereco = pessoa.getEndereco();
        if (endereco == null) { endereco = new Endereco(); pessoa.setEndereco(endereco); }
        EnderecoConta dados = entrada.endereco();
        endereco.setCep(dados.cep()); endereco.setLogradouro(dados.logradouro().strip());
        endereco.setNumero(dados.numero().strip()); endereco.setComplemento(dados.complemento());
        endereco.setBairro(dados.bairro().strip()); endereco.setCidade(dados.cidade().strip()); endereco.setEstado(dados.estado());
        em.flush();
        return resposta(pessoa);
    }

    private PessoaFisica pessoa(long usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId);
        if (usuario == null || !usuario.isAtivo() || usuario.getPessoa() == null)
            throw new ResourceNotFoundException("Cliente não encontrado.");
        PessoaFisica pessoa = em.find(PessoaFisica.class, usuario.getPessoa().getId());
        if (pessoa == null) throw new ResourceNotFoundException("Cliente não encontrado.");
        long ativos = em.createQuery("select count(c) from Cliente c where c.pessoa.id = :pessoa and c.ativo = true", Long.class)
                .setParameter("pessoa", pessoa.getId()).getSingleResult();
        if (ativos == 0) throw new ResourceNotFoundException("Cliente não encontrado.");
        return pessoa;
    }

    private Conta resposta(PessoaFisica pessoa) {
        Endereco e = pessoa.getEndereco();
        EnderecoConta endereco = e == null ? null : new EnderecoConta(e.getCep(), e.getLogradouro(), e.getNumero(), e.getComplemento(), e.getBairro(), e.getCidade(), e.getEstado());
        return new Conta(pessoa.getNome(), pessoa.getEmail(), pessoa.getCpf(), endereco);
    }
}
