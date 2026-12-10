package com.vetmanager.medical;

import java.time.LocalDate;
import java.time.ZoneId;

import com.vetmanager.medical.PreventiveDtos.*;
import com.vetmanager.security.AuthService.Identity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
class PreventiveService {
    private final PreventiveRepository repository;
    private final ZoneId zone;
    private final com.vetmanager.inventory.InventoryStock stock;

    PreventiveService(PreventiveRepository repository, @Value("${vet.agenda.zone}") String zone,
                      com.vetmanager.inventory.InventoryStock stock) {
        this.repository=repository;
        this.zone=ZoneId.of(zone);
        this.stock=stock;
    }

    @Transactional(readOnly=true)
    Catalog catalog(Identity actor) {
        var products=repository.products();
        return new Catalog(products.stream().filter(product -> product.kind()==Kind.VACUNA).map(Vaccine::new).toList(),
                products.stream().filter(product -> product.kind()==Kind.DESPARASITACION).map(DewormingProduct::new).toList(),
                repository.lots(),repository.visits(actor(actor)),zone.getId(),LocalDate.now(zone));
    }

    @Transactional
    void product(Identity actor, ProductInput input) {
        stock.lockActor(actor(actor));
        try {
            repository.createProduct(actor(actor),input);
        } catch (DataIntegrityViolationException ex) {
            throw new MedicalError(409,"El código del producto ya existe.");
        }
    }

    @Transactional
    void lot(Identity actor, LotInput input) {
        stock.lockActor(actor(actor));
        if (input.expiresAt().getYear()<1000 || input.expiresAt().getYear()>9998) {
            throw new MedicalError(422,"Usa una fecha de caducidad válida.");
        }
        repository.requireProduct(input.productId());
        try {
            repository.createLot(actor(actor),input);
        } catch (DataIntegrityViolationException ex) {
            throw new MedicalError(409,"El lote ya existe para este producto.");
        }
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    void apply(Identity actor, ApplicationInput input) {
        stock.lockActor(actor(actor));
        var visit=repository.lockVisit(input.consultationId(),actor(actor));
        repository.requireProduct(input.productId());
        Product product=repository.products().stream().filter(item -> item.id().equals(Long.toString(input.productId())))
                .findFirst().orElseThrow(() -> new MedicalError(422,"El producto no está disponible."));
        LocalDate date=input.appliedAt().atZone(zone).toLocalDate();
        if (date.getYear()<1000 || date.getYear()>9998) throw new MedicalError(422,"Usa una fecha de aplicación válida.");
        if (input.nextDate()!=null && (!input.nextDate().isAfter(date) || input.nextDate().getYear()>9998)) {
            throw new MedicalError(422,"La próxima aplicación debe ser posterior a la fecha registrada.");
        }
        Lot lot=null;
        if (input.lotId()!=null) {
            lot=repository.lots().stream().filter(item -> item.id().equals(input.lotId().toString())
                    && item.productId().equals(product.id())).findFirst()
                    .orElseThrow(() -> new MedicalError(422,"El lote no pertenece al producto seleccionado."));
            if (lot.origin().equals("SIN_LOTE") || lot.expiresAt()==null) {
                throw new MedicalError(422,"El lote necesita código y fecha de caducidad.");
            }
            if (lot.expiresAt().isBefore(date)) throw new MedicalError(422,"El lote estaba caducado en la fecha de aplicación.");
        }
        if ((product.kind()==Kind.VACUNA || product.lotControlled()) && lot==null) {
            throw new MedicalError(422,"Selecciona un lote para este producto.");
        }
        boolean own=lot!=null&&lot.origin().equals("PROPIO");
        if(own&&input.stockQuantity()==null)throw new MedicalError(422,"Indica la cantidad de almacén utilizada en la unidad del producto.");
        if(!own&&input.stockQuantity()!=null)throw new MedicalError(422,"La cantidad de almacén corresponde solo a lotes propios.");
        if (input.followsId()!=null) {
            var previous=repository.predecessor(input.followsId(),actor(actor));
            if (previous.pet()!=visit.pet() || previous.product()!=input.productId() || previous.kind()!=product.kind()) {
                throw new MedicalError(422,"La dosis anterior debe corresponder al mismo paciente y producto.");
            }
            if (previous.followed()) throw new MedicalError(409,"La aplicación anterior ya tiene seguimiento.");
            if (!input.appliedAt().isAfter(previous.date().toInstant(java.time.ZoneOffset.UTC))) {
                throw new MedicalError(422,"El seguimiento debe ser posterior a la aplicación anterior.");
            }
        }
        long application;
        try {
            application=repository.insert(actor(actor),visit.vet(),product,lot,input);
        } catch (DataIntegrityViolationException ex) {
            throw new MedicalError(409,"No se pudo registrar la aplicación. Revisa si el seguimiento ya fue registrado.");
        }
        if(own)stock.consumeClinical(actor(actor),application,input.productId(),input.lotId(),input.stockQuantity());
    }

    @Transactional(readOnly=true)
    History history(Identity actor,long pet) {
        if (!repository.accessible(actor(actor),pet)) throw new MedicalError(404,"Historial preventivo no disponible.");
        var rows=repository.history(actor(actor),pet);
        return new History(zone.getId(),LocalDate.now(zone),
                rows.stream().filter(row -> row.kind()==Kind.VACUNA).map(VaccineApplication::new).toList(),
                rows.stream().filter(row -> row.kind()==Kind.DESPARASITACION).map(DewormingApplication::new).toList());
    }

    @Transactional(readOnly=true)
    Calendar calendar(Identity actor,LocalDate from,LocalDate until) {
        if (from.getYear()<1000 || until.getYear()>9998 || !until.isAfter(from)
                || java.time.temporal.ChronoUnit.DAYS.between(from,until)>366) {
            throw new MedicalError(422,"Selecciona un rango de 1 a 366 días.");
        }
        LocalDate today=LocalDate.now(zone);
        return new Calendar(zone.getId(),today,repository.due(actor(actor),from,until,false,today));
    }

    @Transactional(readOnly=true)
    Calendar reminders(Identity actor,int days) {
        LocalDate today=LocalDate.now(zone);
        return new Calendar(zone.getId(),today,repository.due(actor(actor),today,today.plusDays(days+1L),true,today));
    }

    private static long actor(Identity actor) { return Long.parseLong(actor.id()); }
}
