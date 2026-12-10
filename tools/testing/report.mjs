import fs from 'node:fs';
import path from 'node:path';
const root=path.resolve(import.meta.dirname,'../..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
function junit(xml){const tag=xml.match(/<testsuites?\b[^>]*>/)?.[0];if(!tag)throw Error('JUnit inválido');const value=k=>Number(tag.match(new RegExp(k+'="([0-9]+)"'))?.[1]??0);return {tests:value('tests'),failures:value('failures'),errors:value('errors'),skipped:value('skipped')};}
function javaSuites(dir){return fs.readdirSync(path.join(root,dir)).filter(n=>n.startsWith('TEST-')&&n.endsWith('.xml')&&!n.includes('BrowserE2EIT')).map(n=>({file:dir+'/'+n,...junit(read(dir+'/'+n))}));}
const suites=[...javaSuites('backend/target/surefire-reports'),...javaSuites('backend/target/failsafe-reports')];
const backend=suites.reduce((a,s)=>{for(const k of Object.keys(a))a[k]+=s[k];return a;},{tests:0,failures:0,errors:0,skipped:0});
const frontend=junit(read('frontend/test-results/unit/junit.xml'));
const browser=JSON.parse(read('frontend/test-results/e2e/results.json')).stats;
const jacoco=read('backend/target/site/jacoco/jacoco.xml');
const counters=[...jacoco.matchAll(/<counter type="(LINE|BRANCH)" missed="(\d+)" covered="(\d+)"\s*\/>/g)];
if(!counters.length)throw Error('JaCoCo sin contadores de cobertura');
const backendCoverage={};for(const m of counters)backendCoverage[m[1].toLowerCase()]=100*Number(m[3])/(Number(m[2])+Number(m[3]));
const v8=JSON.parse(read('frontend/coverage/vetmanager-frontend/coverage-summary.json')).total;
const coverage={backend:backendCoverage,frontend:{line:v8.lines.pct,branch:v8.branches.pct}};
const report={generatedAt:new Date().toISOString(),backend,frontend,e2e:{passed:browser.expected,failed:browser.unexpected,flaky:browser.flaky,skipped:browser.skipped},coverage,suites,notice:'Resultados de los artefactos locales; ejecutar suites antes de generar. E2E no se suma a JaCoCo/V8.'};
const output=path.join(root,process.argv.includes('--phase30')?'docs/security/phase30':'docs/testing');fs.mkdirSync(output,{recursive:true});fs.writeFileSync(path.join(output,'resultados.json'),JSON.stringify(report,null,2)+'\n');
console.log(JSON.stringify({backend,frontend,e2e:report.e2e,coverage},null,2));
if(backend.failures+backend.errors+backend.skipped+frontend.failures+frontend.errors+frontend.skipped+browser.unexpected+browser.flaky+browser.skipped)process.exitCode=1;
if(process.argv.includes('--check-coverage')){const baseline=JSON.parse(read('docs/testing/coverage-baseline.json'));for(const [layer,count] of Object.entries({backend:backend.tests,frontend:frontend.tests,e2e:browser.expected}))if(count<baseline.minimumTests[layer]){console.error(`Faltan pruebas ${layer}: ${count}`);process.exitCode=1;}for(const layer of ['backend','frontend'])for(const metric of ['line','branch'])if(!Number.isFinite(coverage[layer][metric])||coverage[layer][metric]<baseline[layer][metric]){console.error(`Regresión ${layer}.${metric}: ${coverage[layer][metric]} < ${baseline[layer][metric]}`);process.exitCode=1;}}
