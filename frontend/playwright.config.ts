import {defineConfig} from '@playwright/test';import fs from 'node:fs';
const file=process.env['VET_E2E_BOOTSTRAP'];if(!file)throw Error('Run through backend -Pe2e: no arbitrary environment/production URL is accepted');
const bootstrap=JSON.parse(fs.readFileSync(file,'utf8'));const url=new URL(bootstrap.baseURL);if(url.protocol!=='https:'||url.hostname!=='127.0.0.1')throw Error('Only isolated loopback HTTPS');
export default defineConfig({testDir:'./e2e',fullyParallel:false,workers:1,forbidOnly:true,retries:0,timeout:35000,expect:{timeout:12000},
 outputDir:'test-results/e2e/artifacts',reporter:[['list'],['html',{outputFolder:'test-results/e2e/html',open:'never'}],['junit',{outputFile:'test-results/e2e/junit.xml'}],['json',{outputFile:'test-results/e2e/results.json'}]],
 use:{baseURL:bootstrap.baseURL,channel:'msedge',headless:true,ignoreHTTPSErrors:true,timezoneId:'America/Mexico_City',trace:'retain-on-failure',screenshot:'only-on-failure',video:'off'},
 webServer:{command:'node e2e/server.mjs',url:bootstrap.baseURL+'/__ready',ignoreHTTPSErrors:true,reuseExistingServer:false,timeout:30000}
});
