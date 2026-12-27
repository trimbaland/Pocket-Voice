/** Real Chromium browser regression against the exact worker and in-memory SQLite.
 * All data synthetic; this HTTP server is loopback-only and NOT an auth deployment. */
import fs from 'node:fs';
import {createServer} from 'node:http';
import {DatabaseSync} from 'node:sqlite';
import {chromium} from 'playwright';
import worker from '../v1-web/dist/server/index.js';
const db=new DatabaseSync(':memory:');
db.exec(fs.readFileSync(new URL('../v1-web/dist/drizzle/0000_notes.sql',import.meta.url),'utf8'));
const env={DB:{prepare(sql){return {bind(...args){return {sql,args,async all(){return {results:db.prepare(sql).all(...args)}}}}}},async batch(stmts){db.exec('BEGIN');try{let results=stmts.map(({sql,args})=>({results:db.prepare(sql).all(...args)}));db.exec('COMMIT');return results;}catch(e){db.exec('ROLLBACK');throw e}}}};
const server=createServer(async(req,res)=>{
 try{
  const origin='http://127.0.0.1:'+server.address().port;
  const headers=new Headers(req.headers);
  headers.set('oai-authenticated-user-id','browser-qa-only');
  const chunks=[];for await(const chunk of req)chunks.push(chunk);
  const response=await worker.fetch(new Request(origin+req.url,{method:req.method,headers,...(chunks.length?{body:Buffer.concat(chunks)}:{})}),env);
  res.writeHead(response.status,Object.fromEntries(response.headers));res.end(Buffer.from(await response.arrayBuffer()));
 }catch(e){console.error(e);res.writeHead(500);res.end('Test server failed');}
});
await new Promise(r=>server.listen(0,'127.0.0.1',r));
const origin='http://127.0.0.1:'+server.address().port;
const dir=new URL('../build/results/browser/',import.meta.url);
fs.mkdirSync(dir,{recursive:true});
let passed=0,failed=0;
function check(id,ok,evidence){console.log([id,ok?'PASS':'FAIL',evidence].join('\t'));ok?passed++:failed++;}
const browser=await chromium.launch({headless:true});
try{
 const page=await browser.newPage({viewport:{width:393,height:852},isMobile:true,hasTouch:true,deviceScaleFactor:1});
 let errors=[];page.on('pageerror',e=>errors.push(e.message));
 await page.addInitScript(()=>{window.SpeechRecognition=undefined;window.webkitSpeechRecognition=undefined;});
 await page.goto(origin);await page.locator('#count').filter({hasText:/0 saved/}).waitFor();
 check('B01',await page.locator('#speak').isVisible(),'Mobile capture visible');
 for(const w of [320,393,1280]){
  await page.setViewportSize({width:w,height:852});
  check('B02-'+w,await page.evaluate(w=>innerWidth<=w+1&&document.documentElement.clientWidth<=w+1&&document.documentElement.scrollWidth<=w+1,w),'Page fits actual declared viewport (no automatic zoom-out)');
  check('B03-'+w,(await page.locator('#type').boundingBox()).height>=44,'Primary capture tap target at least 44 CSS px');
  await page.screenshot({path:new URL('empty-'+w+'.png',dir).pathname,fullPage:true});
 }
 await page.setViewportSize({width:393,height:852});
 await page.locator('#type').click();
 check('B04',await page.locator('#entry').evaluate(el=>document.activeElement===el),'Opening modal focuses text field');
 await page.locator('#entry').fill('Make a note that I want to make a fashion app');
 await page.locator('#editor button[type=submit]').focus();
 await page.keyboard.press('Tab');
 check('B05',await page.locator('#entry').evaluate(el=>document.activeElement===el),'Tab loops within dialog');
 await page.keyboard.press('Shift+Tab');
 check('B06',await page.locator('#editor button[type=submit]').evaluate(el=>document.activeElement===el),'Reverse tab loops within dialog');
 let reject=true;await page.route('**/api/notes',async route=>{
  if(reject&&route.request().method()==='POST'){reject=false;await route.fulfill({status:503,body:'Synthetic unavailable'});}
  else await route.continue();
 });
 await page.locator('#editor button[type=submit]').click();
 await page.locator('#dialog-status').filter({hasText:/Could not save/}).waitFor();
 check('B07',await page.locator('#entry').inputValue()==='Make a note that I want to make a fashion app','Failed save retains exact entered text');
 check('B08',await page.locator('#dialog-status').isVisible(),'Save error visible inside modal');
 await page.screenshot({path:new URL('mobile-save-error.png',dir).pathname,fullPage:true});
 await page.locator('#editor button[type=submit]').click();
 await page.locator('#overlay').waitFor({state:'hidden'});
 check('B09',await page.locator('.note').count()===1,'Retry saved one note');
 check('B10',await page.locator('#type').evaluate(el=>document.activeElement===el),'Closing modal restores capture focus');
 await page.locator('#type').click();
 await page.locator('#entry').fill('A long thought '+('unbrokenword'.repeat(60)));
 await page.locator('#editor button[type=submit]').click();
 await page.locator('#overlay').waitFor({state:'hidden'});
 await page.setViewportSize({width:320,height:650});
 check('B11',await page.evaluate(()=>innerWidth<=321&&document.documentElement.scrollWidth<=321),'Long unbroken transcript does not widen page');
 check('B15',(await page.locator('.note').first().boundingBox()).height<330,'Pathological long note remains a compact card');
 await page.screenshot({path:new URL('narrow-populated.png',dir).pathname,fullPage:true});
 await page.setViewportSize({width:1280,height:900});
 await page.screenshot({path:new URL('desktop-populated.png',dir).pathname,fullPage:true});
 await page.locator('#speak').click();
 await page.locator('#dialog-status').filter({hasText:/Speech recognition is not available/}).waitFor();
 check('B12',await page.locator('#entry').isVisible(),'Unsupported speech provides typing fallback');
 await page.keyboard.press('Escape');
 check('B13',await page.locator('#overlay').isHidden(),'Escape dismisses dialog');
 check('B14',errors.length===0,'No uncaught browser JS errors: '+errors.join('; '));
}finally{await browser.close();await new Promise(r=>server.close(r));db.close();}
console.log('Real-browser QA: '+passed+' pass / '+failed+' fail');
if(failed)process.exitCode=1;
