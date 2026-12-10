import {Injectable,signal} from '@angular/core';
@Injectable({providedIn:'root'})
export class BranchSelection {readonly id=signal('');set(id:string){this.id.set(id);}clear(){this.id.set('');}}
