const {chromium}=require('playwright'),fs=require('fs'),path=require('path'),assert=require('node:assert/strict'),{spawn}=require('child_process');
const root=path.resolve(__dirname,'..'),temp=path.resolve(process.argv[2]||'work');
const server=spawn('java',['-Dfile.encoding=UTF-8','-cp',path.join(temp,'classes'),'app.shiguang.local.Check',temp,path.join(root,'assets/pc.html')],{stdio:['pipe','pipe','inherit']});
const rl=require('readline').createInterface({input:server.stdout})[Symbol.asyncIterator]();
async function read(cmd){if(cmd)server.stdin.write(cmd+'\n');const line=await rl.next();if(line.done)throw Error('server closed');return line.value}
(async()=>{
let b;
try{
 assert.equal(await read(),'BACKUP_OK');let s=JSON.parse(await read());console.log('Backup, duplicate, restore, corruption, persistence passed');
 const base=s.url;
 assert.equal((await fetch(base+'/library')).status,403);
 b=await chromium.launch({executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true});
 const p=await b.newPage({viewport:{width:1160,height:860},acceptDownloads:true});
 p.setDefaultTimeout(6000);const errors=[];p.on('pageerror',e=>errors.push(e.message));
 async function pair(){
  await p.goto(s.url);await p.fill('#pin',s.code);await p.click('#pair button');await p.waitForSelector('#workspace');
 }
 await pair();
 await p.click('#make');await p.fill('#folderName','参考图');await p.click('#folderForm button');await p.waitForFunction(()=>document.querySelector('#folders').value==='参考图');
 await p.click('#make');await p.fill('#folderName','参考图 / 天空');await p.click('#folderForm button');
 await p.waitForFunction(()=>Array.from(document.querySelector('#folders').options).some(o=>o.value==='参考图/天空'));
 assert.equal(await p.inputValue('#folders'),'参考图/天空','new folder must stay selected after normalization');
 const afterRefresh=await p.evaluate(async()=>{
  const refreshing=pump();
  $('folders').value='参考图';$('folders').dispatchEvent(new Event('change'));
  await refreshing;return $('folders').value;
 });
 assert.equal(afterRefresh,'参考图','delayed refresh replaced current destination');
 const preferred=await p.evaluate(async()=>{
  await Promise.all([load('参考图/天空'),pump()]);
  return $('folders').value;
 });
 assert.equal(preferred,'参考图/天空','upload refresh superseded the new-folder request');
 const f=path.resolve(temp,'boat.jpg');
 await p.fill('#tags','风景 海边');
 await p.setInputFiles('#file',f);
 await p.waitForFunction(()=>document.querySelectorAll('#queue .good').length===1);
 await p.fill('#tags','风景，晚霞');
 await p.setInputFiles('#file',f);await p.waitForFunction(()=>document.querySelectorAll('#queue .good').length===2);
 await p.click('#clearTags');
 await p.evaluate(async()=>{
 const c=document.createElement('canvas');c.width=12;c.height=12;const g=c.getContext('2d');g.fillStyle='#ee124a';g.fillRect(0,0,10,10);
 const data=new DataTransfer();data.items.add(new File([await new Promise(resolve=>c.toBlob(resolve))],'剪贴板.png',{type:'image/png'}));
 document.dispatchEvent(new ClipboardEvent('paste',{clipboardData:data}))
 });
 await p.waitForFunction(()=>document.querySelectorAll('#queue .good').length===3);
 await p.evaluate(()=>{
 const files=new DataTransfer();files.items.add(new File(['DROP TEST'],'拖放测试.txt',{type:'text/plain'}));document.dispatchEvent(new DragEvent('drop',{dataTransfer:files}))
 });
 await p.waitForFunction(()=>document.querySelectorAll('#queue .good').length===4);
 await p.screenshot({path:path.join(temp,'pc-test.png')});
 const dir=fs.mkdtempSync(path.join(temp,'batch'));fs.mkdirSync(path.join(dir,'one'));fs.writeFileSync(path.join(dir,'one','pic.jpg'),'folder import');
 await p.setInputFiles('#directory',dir);await p.waitForFunction(()=>document.querySelectorAll('#queue .good').length===5);
 const data=JSON.parse(await read('data'));
 assert.deepEqual(data.items[0].tags,['风景','海边','晚霞']);
 assert.deepEqual(data.items[0].albums,['参考图/天空']);
 assert.deepEqual(data.items[1].tags,[]);
 assert.equal(data.items.length,4);assert(data.items.every(i=>i.albums[0].startsWith('参考图')));assert(data.items.some(i=>i.albums[0].endsWith('/one')));
 assert.equal((await p.evaluate(async()=>await(await fetch('/library')).json())).library.items.length,0);
 assert.equal(await p.evaluate(async()=>(await fetch('/download/1')).status),404);
 assert.equal(await p.evaluate(async()=>(await fetch('/pair',{method:'POST',headers:{'X-Shiguang':'1','X-Code':'1234'}})).status),403);
 console.log('Browser pairing, new album, drag/drop, paste event, folder tree and upload-only permissions passed');
 s=JSON.parse(await read('share'));await pair();
 const publicView=await p.evaluate(async()=>await(await fetch('/library')).json());
 assert(!publicView.library.items.some(item=>'tags' in item||'note' in item));
 const blob=await p.evaluate(async()=>{
 const post=async(start,data)=>await(await fetch('/part?uid=abcdef7890&name=big.mp4&total=9&start='+start,{method:'POST',headers:{'X-Shiguang':'1'},body:data})).json();
 const a=await post(0,'1234'),b=await post(0,'1234'),c=await post(4,'56789'),d=await post(4,'56789');
 return [a.next,b.next,c.done,d.done,await(await fetch('/download/5')).text()]
 });
 assert.deepEqual(blob,[4,4,true,true,'123456789']);
 const out=await p.evaluate(async()=>Array.from(new Uint8Array(await(await fetch('/download/1')).arrayBuffer())));
 assert(Buffer.from(out).equals(fs.readFileSync(f)));
 const big=require('crypto').randomBytes(5*1024*1024+323);
 let retry=false;
 await p.route('**/part?*',route=>{
   if(!retry && new URL(route.request().url()).searchParams.get('start')==='2097152'){retry=true;return route.abort('connectionreset')}
   return route.continue();
 });
 await p.setInputFiles('#file',{name:'测试 大文件.mp4',mimeType:'video/mp4',buffer:big});
 await p.waitForSelector('#queue .good',{timeout:15000});
 assert(retry);
 const check=await p.context().request.get(s.url+'/download/6');
 assert((await check.body()).equals(big));
 console.log('5 MiB random file with simulated second-chunk disconnect and automatic retry matched.');
 const mp4=path.resolve(temp,'clip18.mp4');
 if(fs.existsSync(mp4)){
  const n=await p.locator('#queue .good').count();
  await p.setInputFiles('#file',mp4);
  await p.waitForFunction(count=>document.querySelectorAll('#queue .good').length===count+1,n);
  const data=JSON.parse(await read('data')),movie=data.items.find(it=>it.name==='clip18.mp4');
  assert(movie);
  const saved=await p.context().request.get(s.url+'/download/'+movie.id);
  assert((await saved.body()).equals(fs.readFileSync(mp4)));
  console.log('JPEG and MP4 retrieved after browser upload are byte-identical to the input files.');
 }
 const parts=await p.evaluate(async()=>{
  const send=async(uid,start,body)=>(await fetch('/part?'+new URLSearchParams({uid,name:uid+'.txt',total:8,start}),{
    method:'POST',headers:{'X-Shiguang':'1'},body
  })).json();
  const results=[];
  results.push(await send('uploadA1',0,'blue'),await send('uploadB2',0,'pink'));
  results.push(await send('uploadA1',4,'boat'),await send('uploadB2',4,'bird'));
  return results.map(r=>[r.next,!!r.done]);
 });
 assert.deepEqual(parts,[[4,false],[4,false],[8,true],[8,true]],'interleaved file progress was discarded');
 const pairedFiles=JSON.parse(await read('data')).items;
 for(const [name,content] of [['uploadA1.txt','blueboat'],['uploadB2.txt','pinkbird']]){
  const it=pairedFiles.find(item=>item.name===name);
  assert(it);assert.equal(await (await p.context().request.get(s.url+'/download/'+it.id)).text(),content);
 }
 console.log('Interleaved uploads kept separate progress, names and bytes');
 assert.equal((await fetch(s.url+'/download/1')).status,403);
 assert.equal(await read('damage'),'CHANGED');
 const broken=await p.evaluate(async()=>Promise.all(['/preview/1','/download/1'].map(async path=>{
  const response=await fetch(path);return [response.status,response.headers.has('Content-Disposition')];
 })));
 assert.deepEqual(broken,[[409,false],[409,false]],'server presented damaged originals as valid');
 assert.equal(await read('damage'),'CHANGED');
 const repaired=await p.context().request.get(s.url+'/download/1');
 assert((await repaired.body()).equals(fs.readFileSync(f)));
 console.log('Preview and download rejected same-size damage, then returned the repaired JPEG intact');
 assert.equal(await read('hide'),'PRIVATE');
 const protectedItem=await p.evaluate(async()=>{
  const listing=await(await fetch('/library')).json();
  return [listing.library.items.some(i=>i.id===1),(await fetch('/preview/1')).status,(await fetch('/download/1')).status,
    (await fetch('/add?id=1&folder=test',{method:'POST',headers:{'X-Shiguang':'1'}})).status];
 });
 assert.deepEqual(protectedItem,[false,404,404,400]);
 console.log('Paired browser cannot list, preview, download or categorize a private item.');
 const problems=[];
 const mixed=await p.evaluate(async()=>{
  const a=new File(['entry-data'],'entry-source.txt'),b=new File(['plain-data'],'plain-source.txt');
  const first={isFile:true,file:ok=>ok(a)};
  const items=[{kind:'file',webkitGetAsEntry:()=>first,getAsFile:()=>a},{kind:'file',webkitGetAsEntry:()=>null,getAsFile:()=>b}];
  const start=amount;
  await document.ondrop({preventDefault(){},dataTransfer:{items,files:[a,b]}});
  return amount-start;
 });
 await p.waitForFunction(()=>!busy);
 if(mixed!==2)problems.push('mixed drop lost a file');
 const last=s.url;s=JSON.parse(await read('share'));
 assert.equal(s.url,last,'test fixture requires same LAN endpoint');
 let sent=0;
 const countPart=req=>{if(new URL(req.url()).pathname==='/part')sent++};
 p.on('request',countPart);
 await p.setInputFiles('#file',[
  {name:'after-one.txt',mimeType:'text/plain',buffer:Buffer.from('unpaired-first')},
  {name:'after-two.txt',mimeType:'text/plain',buffer:Buffer.from('unpaired-second')}
 ]);
 await p.waitForFunction(()=>!busy,null,{timeout:11000});
 p.off('request',countPart);
 if(sent!==1)problems.push('repeated attempts after session ended: '+sent);
 if(!await p.locator('#pin').isVisible())problems.push('no way to re-pair after expiry');
 if(await p.locator('#library .item').count())problems.push('old phone listing remained after expiry');
 assert.deepEqual(problems,[]);
 await p.fill('#pin',s.code+'9');
 assert.equal(await p.locator('#pin').evaluate(node=>node.checkValidity()),false,'never truncate extra digits');
 await p.fill('#pin',s.code.slice(0,4)+' '+s.code.slice(4));
 assert.equal(await p.inputValue('#pin'),s.code);
 await p.click('#pair button');await p.waitForSelector('#workspace');
 assert.equal(await p.locator('#queue .item button').count(),2);
 assert.match(await p.innerText('#retryAll'),/失败项（2）/);
 assert.deepEqual(await p.evaluate(()=>[chunkTimeout(1,false),chunkTimeout(0,true),chunkTimeout(1e11,true)]),[60000,180000,600000]);
 const current=async()=>JSON.parse(await read('data')).items;
 assert(!(await current()).some(it=>it.name.startsWith('after-')),'automatic transfer to a new session');
 await p.click('#retryAll');assert.equal(await p.locator('#retryReview li').count(),2);
 assert.match(await p.innerText('#retryReview'),/连接已更换/);await p.click('#cancelRetry');
 assert(!(await current()).some(it=>it.name.startsWith('after-')),'cancelled retry sent files');
 await p.locator('#queue .item button').first().click();
 assert.equal(await p.locator('#retryReview li').count(),1);
 assert(!(await current()).some(it=>it.name.startsWith('after-')),'individual retry skipped device confirmation');
 await p.click('#approveRetry');await p.waitForFunction(()=>!busy);
 const completed=await current();
 assert.deepEqual(completed.filter(it=>it.name.startsWith('after-')).map(it=>it.name),['after-one.txt']);
 assert.equal(completed.filter(it=>['entry-source.txt','plain-source.txt'].includes(it.name)).length,2);
 console.log('Mixed drop, expired queue pause, fresh pairing and explicit single-file retry passed.');
 await p.click('#retryAll');
 assert.equal(await p.locator('#retryReview li').count(),1);
 assert.match(await p.innerText('#retryReview'),/after-two\.txt/);
 assert.doesNotMatch(await p.innerText('#retryReview'),/after-one\.txt/);
 await p.click('#approveRetry');await p.waitForFunction(()=>!busy);
 assert.equal((await current()).filter(it=>it.name.startsWith('after-')).length,2);
 assert.equal(await p.locator('#queue .item button').count(),0);
 assert(await p.locator('#retryAll').isHidden());
 console.log('Grouped PIN, final sync deadlines and explicit retry of failed items only passed.');
 const pending=await p.evaluate(async()=>Promise.all(['pending001','pending002'].map(async uid=>{
  const r=await fetch('/part?'+new URLSearchParams({uid,name:uid+'.txt',total:16,start:0}),{
   method:'POST',headers:{'X-Shiguang':'1'},body:'some'
  });
  return (await r.json()).next;
 })));
 assert.deepEqual(pending,[4,4]);
 assert.equal(await read('pending'),'2');
 assert.equal(await read('stop'),'CLOSED');await assert.rejects(fetch(s.url+'/library'));
 assert.equal(await read('pending'),'0');
 console.log('Closing the session removed both unfinished transfers');
 assert.deepEqual(errors,[]);console.log('Chunk replay, continuation, read opt-in, byte match, access denial and session close passed');
}finally{server.stdin.end('quit\n');if(b)await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})


