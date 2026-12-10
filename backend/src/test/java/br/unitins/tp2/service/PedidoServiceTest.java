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
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class PedidoServiceTest {
    @Inject PedidoService pedidos;
    @Inject EntityManager em;
    @Inject MinhaContaService contas;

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
        assertThrows(ResourceConflictException.class, () -> pedidos.confirmarPagamentoSimulado(pedido.id()));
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
