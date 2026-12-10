import {Directive,forwardRef,Input} from '@angular/core';
import {AbstractControl,NG_VALIDATORS,ValidationErrors,Validator} from '@angular/forms';
export const DecimalPatterns={amount:'[0-9]{1,12}(\\.[0-9]{1,2})?',quantity:'[0-9]{1,12}(\\.[0-9]{1,6})?'} as const;
export type DecimalKind='amount'|'positiveAmount'|'quantity'|'nonNegativeQuantity';
export function validDecimal(value:unknown,kind:DecimalKind):boolean{
 const text=String(value??'');const amount=kind==='amount'||kind==='positiveAmount';
 if(!new RegExp('^(?:'+(amount?DecimalPatterns.amount:DecimalPatterns.quantity)+')$').test(text))return false;
 return kind==='amount'||kind==='nonNegativeQuantity'||/[1-9]/.test(text);
}
@Directive({selector:'input[vetDecimal]',providers:[{provide:NG_VALIDATORS,useExisting:forwardRef(()=>DecimalValidator),multi:true}]})
export class DecimalValidator implements Validator{
 private changed=()=>{};private kind:DecimalKind='amount';
 @Input()set vetDecimal(value:DecimalKind){this.kind=value;this.changed();}
 validate(control:AbstractControl):ValidationErrors|null{return control.value===null||control.value===undefined||control.value===''?null:validDecimal(control.value,this.kind)?null:{vetDecimal:{kind:this.kind}};}
 registerOnValidatorChange(fn:()=>void){this.changed=fn;}
}
