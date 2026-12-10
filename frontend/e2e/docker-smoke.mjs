import fs from 'node:fs';
import path from 'node:path';
import {chromium,expect} from '@playwright/test';
const root=path.resolve(import.meta.dirname,'../..');
const envFile=path.resolve(process.argv[2]??'');
if(!envFile.startsWith(path.join(root,'output','docker')+path.sep))throw Error('Only an isolated laboratory env is accepted');
const env=Object.fromEntries(fs.readFileSync(envFile,'utf8').split(/\r?\n/).filter(line=>line&&!line.startsWith('#')).map(line=>{const n=line.indexOf('=');return [line.slice(0,n),line.slice(n+1)];}));
const url=new URL(env.VET_ORIGIN);
if(!env.COMPOSE_PROJECT_NAME.startsWith('vetmanager31-')||url.protocol!=='https:'||!['localhost','127.0.0.1'].includes(url.hostname))throw Error('Loopback Docker lab only');
const password=fs.readFileSync(path.join(env.SECRETS_DIR,'bootstrap_password'),'utf8').trim();
const browser=await chromium.launch({channel:'msedge',headless:true});
try{
 const context=await browser.newContext({ignoreHTTPSErrors:true,viewport:{width:1440,height:1000}});
 const page=await context.newPage();
 await page.goto(env.VET_ORIGIN+'/login');
 await page.getByLabel('Usuario',{exact:true}).fill(env.VET_BOOTSTRAP_LOGIN);
 await page.getByLabel('Contraseña',{exact:true}).fill(password);
 await page.getByRole('button',{name:'Iniciar sesión',exact:true}).click();
 await expect(page).toHaveURL(/\/inicio$/);
 await page.screenshot({path:path.join(root,'output/docker/dashboard.png'),fullPage:true});
 await page.goto(env.VET_ORIGIN+'/usuarios');
 await expect(page.getByRole('heading',{name:'Usuarios y permisos',exact:true})).toBeVisible();
 await page.getByRole('button',{name:'Menú de perfil',exact:true}).click();
 await page.getByRole('menuitem',{name:'Cerrar sesión'}).click();
 await expect(page).toHaveURL(/\/login/);
 console.log('PASS Edge browser: Angular production, HTTPS, JWT/cookies, users route, logout.');
}finally{await browser.close();}
