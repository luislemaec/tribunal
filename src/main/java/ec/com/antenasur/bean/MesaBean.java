package ec.com.antenasur.bean;

import java.io.Serializable;
import java.util.List;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import ec.com.antenasur.model.Geograp;
import ec.com.antenasur.model.tec.Mesa;
import ec.com.antenasur.model.tec.Recinto;
import ec.com.antenasur.service.tec.MesaService;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@RequestScoped
@NoArgsConstructor
@Named
public class MesaBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Setter
    @Getter
    private Mesa mesa;

    @Setter
    @Getter
    private Recinto recinto;

    @Inject
    private MesaService mesaService;

    public List<Mesa> mesasPorRecintos(List<Recinto> recintos) {
        try {
            return mesaService.getMesasPorRecintos(recintos);
        } catch (Exception e) {
            return null;
        }
    }

}
