package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import br.unitins.tp2.exception.ResourceConflictException;
import br.unitins.tp2.exception.ResourceNotFoundException;
import br.unitins.tp2.model.*;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusMock;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class PedidoServiceTest {
    @Inject PedidoService pedidos;
    @Inject EntityManager em;
    @Inject MinhaContaService contas;
    @Inject ClienteService clientes;
    @Inject NotaFiscalService notas;
    @Inject UsuarioService usuarios;

    record Dados(long usuario, long outro, long veiculo) {}

    private Dados criarDados() {
        return QuarkusTransaction.requiringNew().call(() -> {
            String sufixo = UUID.randomUUID().toString().substring(0, 8);
            PessoaFisica pessoa = pessoa("a" + sufixo, cpf());
            PessoaFisica outra = pessoa("b" + sufixo, cpf());
            Usuario primeiro = usuario(pessoa);
            Usuario segundo = usuario(outra);
            Marca marca = new Marca();
            marca.setNome("Marca " + sufixo);
            em.persist(marca);
            Veiculo v = new Veiculo();
            v.setMarca(marca);
            v.setModelo("Modelo " + sufixo);
            v.setDescricao("Veículo de teste");
            v.setAnoFabricacao(2025);
            v.setAnoModelo(2026);
            v.setCor("Prata");
            v.setChassi(UUID.randomUUID().toString().replace("-", "").substring(0, 17));
            v.setQuilometragem(0);
            v.setValorCusto(new BigDecimal("100.00"));
            v.setValorVenda(new BigDecimal("200.00"));
            em.persist(v);
            em.flush();
            return new Dados(primeiro.getId(), segundo.getId(), v.getId());
        });
    }

    private PessoaFisica pessoa(String nome, String cpf) {
        PessoaFisica pessoa = new PessoaFisica();
        pessoa.setNome(nome);
        pessoa.setEmail(nome + "@example.test");
        pessoa.setCpf(cpf);
        pessoa.setDataNascimento(LocalDate.of(1990, 1, 1));
        em.persist(pessoa);
        Cliente cliente = new Cliente();
        cliente.setPessoa(pessoa);
        em.persist(cliente);
        return pessoa;
    }

    private String cpf() {
        return String.format("%011d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 100_000_000_000L));
    }

    private Usuario usuario(PessoaFisica pessoa) {
        Usuario usuario = new Usuario();
        usuario.setPessoa(pessoa);
        usuario.setLogin(pessoa.getEmail());
        usuario.setPerfis(Set.of(Perfil.CLIENTE));
        em.persist(usuario);
        return usuario;
    }

    @Test
    void reservaBloqueiaOutraContaECancelamentoLibera() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        assertEquals("AGUARDANDO_PAGAMENTO", pedido.estado());
        assertEquals(new BigDecimal("200.00"), pedido.preco());
        assertThrows(ResourceConflictException.class, () -> pedidos.reservar(d.outro(), d.veiculo()));
        assertThrows(ResourceNotFoundException.class, () -> pedidos.buscar(d.outro(), pedido.id()));
        assertThrows(ResourceNotFoundException.class, () -> pedidos.cancelar(d.outro(), pedido.id()));
        assertEquals("CANCELADO", pedidos.cancelar(d.usuario(), pedido.id()).estado());
        assertEquals("AGUARDANDO_PAGAMENTO", pedidos.reservar(d.outro(), d.veiculo()).estado());
    }

    @Test
    void expiracaoRepetidaNaoLiberaReservaPosterior() {
        Dados d = criarDados();
        var primeiro = pedidos.reservar(d.usuario(), d.veiculo());
        QuarkusTransaction.requiringNew().run(() -> em.find(Pedido.class, primeiro.id()).setExpiraEm(Instant.now().minusSeconds(1)));
        pedidos.expirarPendentes();
        assertEquals("EXPIRADO", pedidos.buscar(d.usuario(), primeiro.id()).estado());
        var segundo = pedidos.reservar(d.outro(), d.veiculo());
        pedidos.expirarPendentes();
        assertEquals("AGUARDANDO_PAGAMENTO", pedidos.buscar(d.outro(), segundo.id()).estado());
        assertThrows(ResourceConflictException.class, () -> pedidos.reservar(d.usuario(), d.veiculo()));
    }

    @Test
    void listagemAdministrativaIncluiPedidosDeClientesDiferentes() {
        Dados primeiro = criarDados();
        Dados segundo = criarDados();
        var pedidoUm = pedidos.reservar(primeiro.usuario(), primeiro.veiculo());
        var pedidoDois = pedidos.reservar(segundo.usuario(), segundo.veiculo());
        var listagem = pedidos.listarAdministrativo();
        assertTrue(listagem.stream().anyMatch(p -> p.id().equals(pedidoUm.id())));
        assertTrue(listagem.stream().anyMatch(p -> p.id().equals(pedidoDois.id())));
        assertTrue(listagem.stream().filter(p -> p.id().equals(pedidoUm.id())).findFirst().orElseThrow().clienteNome().startsWith("a"));
    }

    @Test
    void pagamentoSimuladoRespeitaDonoPrazoEConfirmacaoAdministrativa() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        assertThrows(ResourceNotFoundException.class, () -> pedidos.iniciarPagamentoSimulado(d.outro(), pedido.id(), "PIX"));
        var selecionado = pedidos.iniciarPagamentoSimulado(d.usuario(), pedido.id(), "PIX");
        assertEquals("PIX", selecionado.formaPagamento());
        assertEquals("AGUARDANDO_PAGAMENTO", selecionado.estado());
        var confirmado = pedidos.confirmarPagamentoSimulado(pedido.id());
        assertEquals("PAGO_SIMULADO", confirmado.estado());
        assertEquals("PAGO_SIMULADO", pedidos.confirmarPagamentoSimulado(pedido.id()).estado());
        assertThrows(ResourceConflictException.class, () -> pedidos.cancelar(d.usuario(), pedido.id()));
        assertThrows(ResourceConflictException.class, () -> pedidos.reservar(d.outro(), d.veiculo()));
    }

    @Test
    void cartaoSimuladoAprovaENaoPermitePagamentoExpiradoOuSemMetodo() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        assertThrows(ResourceConflictException.class, () -> pedidos.confirmarPagamentoSimulado(pedido.id()));
        assertEquals("PAGO_SIMULADO", pedidos.iniciarPagamentoSimulado(d.usuario(), pedido.id(), "CARTAO").estado());
        Dados outro = criarDados();
        var expirado = pedidos.reservar(outro.usuario(), outro.veiculo());
        QuarkusTransaction.requiringNew().run(() -> em.find(Pedido.class, expirado.id()).setExpiraEm(Instant.now().minusSeconds(1)));
        assertThrows(ResourceConflictException.class, () -> pedidos.iniciarPagamentoSimulado(outro.usuario(), expirado.id(), "BOLETO"));
    }

    @Test
    void clienteAtualizaSomenteSuaContaEEndereco() {
        Dados d = criarDados();
        var originalOutro = contas.buscar(d.outro());
        var endereco = new MinhaContaService.EnderecoConta("77000000", "Rua Um", "123", "", "Centro", "Palmas", "TO");
        var atualizado = contas.atualizar(d.usuario(), new MinhaContaService.AtualizacaoConta("Nome atualizado", endereco));
        assertEquals("Nome atualizado", atualizado.nome());
        assertEquals("Palmas", atualizado.endereco().cidade());
        assertEquals(originalOutro.nome(), contas.buscar(d.outro()).nome());
        assertEquals("Nome atualizado", contas.buscar(d.usuario()).nome());
    }

    @Test
    void historicoDePedidoCanceladoImpedeExclusaoDoCliente() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        pedidos.cancelar(d.usuario(), pedido.id());
        long clienteId = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "select c.id from Cliente c where c.pessoa.id = (select u.pessoa.id from Usuario u where u.id = :id)", Long.class)
                .setParameter("id", d.usuario()).getSingleResult());
        assertThrows(ResourceConflictException.class, () -> clientes.delete(clienteId));
    }

    @Test
    void bancoInicializaNotaNaoSolicitadaEmPedidoSemValorExplicito() {
        Dados d = criarDados();
        QuarkusTransaction.requiringNew().run(() -> {
            long clienteId = em.createQuery("select c.id from Cliente c where c.pessoa.id = (select u.pessoa.id from Usuario u where u.id=:id)", Long.class)
                    .setParameter("id", d.usuario()).getSingleResult();
            em.createNativeQuery("insert into pedido (cliente_id, veiculo_id, preco, criado_em, expira_em, estado) values (:cliente, :veiculo, 200, current_timestamp, current_timestamp, 'CANCELADO')")
                    .setParameter("cliente", clienteId).setParameter("veiculo", d.veiculo()).executeUpdate();
            Object valor = em.createNativeQuery("select nota_solicitada from pedido where veiculo_id=:veiculo")
                    .setParameter("veiculo", d.veiculo()).getSingleResult();
            assertEquals(Boolean.FALSE, valor);
        });
    }

    @Test
    void historicoCanceladoImpedeRemoverVeiculoPelaNotaDeEntrada() {
        Dados d = criarDados();
        long notaId = QuarkusTransaction.requiringNew().call(() -> {
            var nota = new NotaFiscal(); nota.setNumero("ENT-" + UUID.randomUUID()); nota.setSerie("1"); nota.setEntrada(true); nota.setDataEmissao(LocalDate.now());
            var item = new ItemNotaFiscal(); item.setProduto(em.find(Veiculo.class, d.veiculo())); item.setQuantidade(1); item.setValorUnitario(new BigDecimal("100"));
            nota.substituirItens(java.util.List.of(item)); em.persist(nota); em.flush(); return nota.getId();
        });
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        pedidos.cancelar(d.usuario(), pedido.id());
        assertThrows(ResourceConflictException.class, () -> notas.excluir(notaId));
    }

    @Test
    void pagamentoGeraNotaDeSaidaComPrecoReservado() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        QuarkusTransaction.requiringNew().run(() -> em.find(Veiculo.class, d.veiculo()).setValorVenda(new BigDecimal("250.00")));
        pedidos.iniciarPagamentoSimulado(d.usuario(), pedido.id(), "CARTAO");
        var nota = pedidos.consultarNota(d.usuario(), pedido.id());
        assertThrows(ResourceNotFoundException.class, () -> pedidos.consultarNota(d.outro(), pedido.id()));
        assertThrows(ResourceConflictException.class, () -> notas.excluir(nota.id()));
        assertEquals(nota.id(), pedidos.tentarNotaManualmente(pedido.id()).notaId());
        QuarkusTransaction.requiringNew().run(() -> {
            var notas = em.createQuery("select n from NotaFiscal n join n.itens i where i.produto.id=:veiculo and n.entrada=false", NotaFiscal.class)
                    .setParameter("veiculo", d.veiculo()).getResultList();
            assertEquals(1, notas.size());
            assertEquals(0, new BigDecimal("200.00").compareTo(notas.get(0).getValorTotal()));
            assertEquals(StatusVeiculo.VENDIDO, em.find(Veiculo.class, d.veiculo()).getStatus());
        });
    }

    @Test
    void falhaDaNotaPreservaPagamentoEVeiculoReservado() {
        QuarkusMock.installMockForType(new NotaFiscalServiceImpl() {
            @Override public NotaFiscal criarPorPedido(long id) { throw new RuntimeException("falha simulada"); }
        }, NotaFiscalService.class);
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        var pago = pedidos.iniciarPagamentoSimulado(d.usuario(), pedido.id(), "CARTAO");
        assertEquals("PAGO_SIMULADO", pago.estado());
        assertTrue(pago.notaPendente());
        QuarkusTransaction.requiringNew().run(() -> {
            assertEquals(StatusVeiculo.RESERVADO, em.find(Veiculo.class, d.veiculo()).getStatus());
            em.find(Pedido.class, pedido.id()).setExpiraEm(Instant.now().minusSeconds(1));
        });
        pedidos.expirarPendentes();
        assertEquals("PAGO_SIMULADO", pedidos.buscar(d.usuario(), pedido.id()).estado());
        assertThrows(ResourceConflictException.class, () -> pedidos.reservar(d.outro(), d.veiculo()));
    }

    @Test
    void tentativaManualCriaNotaPendenteUmaUnicaVez() {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = em.find(Pedido.class, pedido.id());
            p.setEstado("PAGO_SIMULADO"); p.setNotaSolicitada(true); p.setFormaPagamento("PIX");
        });
        var primeira = pedidos.tentarNotaManualmente(pedido.id());
        assertFalse(primeira.notaPendente()); assertNotNull(primeira.notaId());
        assertEquals(primeira.notaId(), pedidos.tentarNotaManualmente(pedido.id()).notaId());
    }

    @Test
    void tentativasManuaisSimultaneasCriamUmaUnicaNota() throws Exception {
        Dados d = criarDados();
        var pedido = pedidos.reservar(d.usuario(), d.veiculo());
        QuarkusTransaction.requiringNew().run(() -> {
            Pedido p = em.find(Pedido.class, pedido.id());
            p.setEstado("PAGO_SIMULADO"); p.setNotaSolicitada(true); p.setFormaPagamento("PIX");
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            var inicio = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Long> tentar = () -> { inicio.await(); return pedidos.tentarNotaManualmente(pedido.id()).notaId(); };
            var primeira = pool.submit(tentar); var segunda = pool.submit(tentar);
            inicio.countDown();
            assertNotNull(primeira.get()); assertEquals(primeira.get(), segunda.get());
        }
        long quantidade = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "select count(n) from NotaFiscal n where n.pedido.id = :id", Long.class)
                .setParameter("id", pedido.id()).getSingleResult());
        assertEquals(1, quantidade);
    }

    @Test
    void exclusaoEAlteracaoDePerfilSimultaneasPreservamClienteAtivo() throws Exception {
        QuarkusMock.installMockForType(new KeycloakUsuariosService() {
            @Override public void atualizar(String id, boolean ativo, Set<Perfil> perfis, String senha) { }
        }, KeycloakUsuariosService.class);
        Dados d = criarDados();
        long clienteId = QuarkusTransaction.requiringNew().call(() -> {
            Usuario u = em.find(Usuario.class, d.usuario());
            u.setPerfis(Set.of(Perfil.ADMINISTRADOR)); u.setKeycloakId("teste-" + UUID.randomUUID());
            return em.createQuery("select c.id from Cliente c where c.pessoa.id=:id", Long.class)
                    .setParameter("id", u.getPessoa().getId()).getSingleResult();
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            var inicio = new java.util.concurrent.CountDownLatch(1);
            var remover = pool.submit(() -> { inicio.await(); try { clientes.delete(clienteId); } catch (ResourceConflictException ignored) { } return null; });
            var alterar = pool.submit(() -> { inicio.await(); usuarios.update(d.usuario(), new br.unitins.tp2.dto.UsuarioUpdateDTO(null, true, Set.of(2L))); return null; });
            inicio.countDown(); remover.get(); alterar.get();
        }
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = em.find(Usuario.class, d.usuario());
            assertTrue(u.getPerfis().contains(Perfil.CLIENTE));
            var registros = em.createQuery("select c from Cliente c where c.pessoa.id=:id", Cliente.class)
                    .setParameter("id", u.getPessoa().getId()).getResultList();
            assertEquals(1, registros.size()); assertTrue(registros.get(0).isAtivo());
        });
    }

    @Test
    void duasReservasSimultaneasAceitamUma() throws Exception {
        Dados d = criarDados();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var inicio = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.Callable<Boolean> primeiro = () -> reservarApos(inicio, d.usuario(), d.veiculo());
            java.util.concurrent.Callable<Boolean> segundo = () -> reservarApos(inicio, d.outro(), d.veiculo());
            var a = pool.submit(primeiro);
            var b = pool.submit(segundo);
            inicio.countDown();
            assertNotEquals(a.get(), b.get());
        }
    }

    private boolean reservarApos(java.util.concurrent.CountDownLatch inicio, long usuario, long veiculo) throws Exception {
        inicio.await();
        try {
            pedidos.reservar(usuario, veiculo);
            return true;
        } catch (ResourceConflictException e) {
            return false;
        }
    }
}
