import {TestBed} from '@angular/core/testing';import {Component,signal} from '@angular/core';import {FormsModule} from '@angular/forms';import {DecimalKind,DecimalValidator,validDecimal} from './decimal-validator';
import cases from '../../../../../backend/src/test/resources/contracts/decimals.json';
@Component({imports:[FormsModule,DecimalValidator],template:'<form #form="ngForm"><input name="value" [(ngModel)]="value" [vetDecimal]="kind()" required><span>{{form.invalid}}</span></form>'})class Probe{value='0';kind=signal<DecimalKind>('quantity');}
describe('Contrato decimal compartido con Bean Validation',()=>{
 it('respeta los mismos límites y ceros permitidos que Java',()=>{for(const row of cases)expect(validDecimal(row.value,row.kind as DecimalKind),row.kind+' '+row.value).toBe(row.valid);});
 it('rechaza formatos no decimales sin convertirlos a Number',()=>{for(const value of ['1e3','NaN','Infinity','1,50','-1'])expect(validDecimal(value,'amount')).toBe(false);});
 it('invalida ngForm y recalcula al cambiar de cantidad a importe',async()=>{const fixture=TestBed.createComponent(Probe);fixture.detectChanges();await fixture.whenStable();fixture.detectChanges();expect(fixture.nativeElement.querySelector('span').textContent).toBe('true');fixture.componentInstance.kind.set('amount');await fixture.whenStable();fixture.detectChanges();expect(fixture.nativeElement.querySelector('span').textContent).toBe('false');});
});
