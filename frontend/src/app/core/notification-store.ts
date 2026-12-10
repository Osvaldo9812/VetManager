import {inject,Injectable,signal} from '@angular/core';import {NotificationApi} from '../services/notification-api';
@Injectable({providedIn:'root'})export class NotificationStore{
 private readonly api=inject(NotificationApi);readonly count=signal<number|null>(null);private sequence=0;
 refresh(){const sequence=++this.sequence;this.api.unread().subscribe({next:r=>{if(sequence===this.sequence)this.count.set(r.count);},error:()=>{if(sequence===this.sequence)this.count.set(null);}});}
 clear(){++this.sequence;this.count.set(null);}
}
