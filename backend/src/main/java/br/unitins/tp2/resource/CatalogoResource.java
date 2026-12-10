package br.unitins.tp2.resource;

import java.util.List;
import java.math.BigDecimal;

import br.unitins.tp2.dto.CatalogoVeiculoResponse;
import br.unitins.tp2.model.Veiculo;
import br.unitins.tp2.model.StatusVeiculo;
import br.unitins.tp2.exception.ResourceNotFoundException;
import br.unitins.tp2.service.VeiculoService;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.PathParam;
import br.unitins.tp2.exception.ValidationException;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("catalogo/veiculos")
@Produces(MediaType.APPLICATION_JSON)
public class CatalogoResource {
    @Inject VeiculoService veiculos;

    @GET
    @Transactional
    public List<CatalogoVeiculoResponse> listar(@QueryParam("anoModelo") Integer anoModelo,
            @QueryParam("modelo") String modelo, @QueryParam("marcaId") Long marcaId,
            @QueryParam("precoMinimo") BigDecimal precoMinimo, @QueryParam("precoMaximo") BigDecimal precoMaximo) {
        if ((precoMinimo != null && precoMinimo.signum() < 0) || (precoMaximo != null && precoMaximo.signum() < 0)
                || (precoMinimo != null && precoMaximo != null && precoMinimo.compareTo(precoMaximo) > 0)) {
            throw ValidationException.of("preco", "Faixa de preço inválida.");
        }
        return veiculos.listarDisponiveis(anoModelo, modelo, marcaId).stream()
                .filter(v -> precoMinimo == null || v.getValorVenda().compareTo(precoMinimo) >= 0)
                .filter(v -> precoMaximo == null || v.getValorVenda().compareTo(precoMaximo) <= 0)
                .map(this::response).toList();
    }

    @GET
    @Path("{id}")
    @Transactional
    public CatalogoVeiculoResponse detalhar(@PathParam("id") long id) {
        Veiculo veiculo = veiculos.buscar(id);
        if (!veiculo.isAtivo() || veiculo.getStatus() != StatusVeiculo.DISPONIVEL)
            throw new ResourceNotFoundException("Veículo não encontrado.");
        return response(veiculo);
    }

    private CatalogoVeiculoResponse response(Veiculo v) {
        return new CatalogoVeiculoResponse(v.getId(), v.getDescricao(), v.getValorVenda(), v.getMarca().getId(),
                v.getModelo(), v.getAnoFabricacao(), v.getAnoModelo(), v.getCor(),
                v.getMarca().getNome(), v.getStatus().name());
    }
}
