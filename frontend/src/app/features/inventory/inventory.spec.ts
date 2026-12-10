import {TestBed} from '@angular/core/testing';
import {signal} from '@angular/core';
import {of} from 'rxjs';
import {InventoryPage} from './inventory';
import {InventoryApi,InventoryDetail} from '../../services/inventory-api';
import {AuthService} from '../../services/auth-service';

describe('Inventario',()=>{
  beforeEach(()=>TestBed.configureTestingModule({providers:[
    {provide:AuthService,useValue:{user:signal({permissions:['INVENTORY_READ','INVENTORY_ADJUST']})}},
    {provide:InventoryApi,useValue:{context:()=>of({categories:[],presentations:[],suppliers:[],today:'2026-11-05',zone:'America/Mexico_City'}),
      products:()=>of([]),alerts:()=>of([]),movements:()=>of([])}},
  ]}));
  it('reserva las acciones de almacén a sus permisos específicos',()=>{
    const fixture=TestBed.createComponent(InventoryPage);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Farmacia e inventario');
    expect(fixture.nativeElement.textContent).not.toContain('Agregar producto');
    expect(fixture.nativeElement.textContent).not.toContain('Descargar reporte CSV');
    expect(fixture.componentInstance.canMove()).toBe(false);
  });
  it('conserva la versión observada al iniciar un conteo',()=>{
    const page=TestBed.createComponent(InventoryPage).componentInstance;
    page.detail={product:{},batches:[{id:'1',quantity:'10',version:2}],movements:[],changes:[]} as unknown as InventoryDetail;
    page.adjustment.batchId='1';page.adjustmentSelected();page.detail!.batches[0].version=3;
    expect(page.adjustment.expectedVersion).toBe(2);
    expect(page.adjustment.observed).toBe('10');expect(page.adjustment.counted).toBe('');
  });
});
