import https from 'node:https';import http from 'node:http';import fs from 'node:fs';import path from 'node:path';
const root=path.resolve('dist/vetmanager-frontend/browser');const backend=new URL(process.env.VET_E2E_BACKEND_URL??'');
if(backend.protocol!=='http:'||backend.hostname!=='127.0.0.1'||!process.env.VET_E2E_BOOTSTRAP)throw Error('Only an isolated loopback backend supplied by BrowserE2EIT is allowed');
const mime={'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json','.svg':'image/svg+xml','.woff2':'font/woff2','.png':'image/png'};
const server=https.createServer({pfx:fs.readFileSync(process.env.VET_E2E_TLS_PFX),passphrase:process.env.VET_E2E_TLS_PASSWORD},(req,res)=>{
 res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('X-Frame-Options','DENY');res.setHeader('Referrer-Policy','no-referrer');res.setHeader('Content-Security-Policy',"object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'");
 if(req.url==='/__ready'){res.end('isolated-e2e-ready');return;}
 if(req.url.startsWith('/api/v1/')){const target=http.request(new URL(req.url,backend),{method:req.method,headers:{...req.headers,host:backend.host}},response=>{res.writeHead(response.statusCode??502,response.headers);response.pipe(res);});target.on('error',()=>{res.writeHead(502);res.end('Isolated backend unavailable');});req.pipe(target);return;}
 const pathname=decodeURIComponent(new URL(req.url,'https://localhost').pathname);let file=path.resolve(root,'.'+pathname);if(file!==root&&!file.startsWith(root+path.sep)){res.writeHead(403);res.end();return;}
 if(!fs.existsSync(file)||!fs.statSync(file).isFile())file=path.join(root,'index.html');res.setHeader('Content-Type',mime[path.extname(file)]??'application/octet-stream');res.setHeader('Cache-Control','no-store');fs.createReadStream(file).pipe(res);
});server.listen(Number(process.env.VET_E2E_PORT),'127.0.0.1');for(const signal of ['SIGINT','SIGTERM'])process.on(signal,()=>server.close(()=>process.exit()));
