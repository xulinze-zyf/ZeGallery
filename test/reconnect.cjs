const assert=require('node:assert/strict');
const {chromium}=require('playwright');
const fs=require('node:fs'),path=require('node:path');
const html=fs.readFileSync(path.join(__dirname,'../assets/pc.html'),'utf8');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 let problems=0;
 const check=(ok,label)=>{if(!ok){problems++;console.error('FAILED '+label)}};
 try{
  for(const scenario of ['lost-library','double-submit','expired']){
   const p=await browser.newPage({viewport:{width:1024,height:800}});
   p.setDefaultTimeout(3800);
   let paired=false,posts=0,library=0,failed=false;
   const errors=[];p.on('pageerror',e=>errors.push(e.message));
   await p.route('**/*',async route=>{
    const u=new URL(route.request().url());
    if(u.pathname==='/')return route.fulfill({contentType:'text/html',body:html});
    if(u.pathname==='/pair'){
     posts++;
     if(scenario==='double-submit')await new Promise(resolve=>setTimeout(resolve,120));
     paired=true;return route.fulfill({json:{}});
    }
    if(u.pathname==='/library'){
     library++;
     if(!paired)return route.fulfill({status:403,json:{error:'请重新配对'}});
     if(scenario==='lost-library'&&!failed){failed=true;return route.abort('connectionreset')}
     return route.fulfill({json:{share:false,defaultFolder:'旅行',library:{folders:['旅行'],items:[]}}});
    }
    return route.fulfill({status:404,body:''});
   });
   await p.goto('https://pick.example.invalid/');await p.waitForLoadState('networkidle');
   assert.equal(library,1);
   await p.fill('#pin','00000000');
   await p.evaluate(twice=>{
    document.querySelector('#pair').requestSubmit();
    if(twice)document.querySelector('#pair').requestSubmit();
   },scenario==='double-submit');
   await p.waitForLoadState('networkidle');
   if(scenario==='lost-library'){
    await p.waitForFunction(()=>document.querySelector('#message').textContent||!document.querySelector('#workspace').hidden);
    if(await p.locator('#workspace').isHidden())await p.locator('#pair button').first().click();
    try{await p.waitForSelector('#workspace',{timeout:1900})}catch(e){}
    check(await p.locator('#workspace').isVisible()&&posts===1&&library===3,'reopen interrupted library without a second pairing request');
   }else{
    await p.waitForSelector('#workspace');
    check(posts===1,'one connection request per pairing action');
    if(scenario==='expired'){
     await p.fill('#tags','previous');
     await p.click('#make');await p.fill('#folderName','personal');
     paired=false;
     await p.evaluate(()=>load().catch(()=>{}));
     await p.waitForSelector('#pin');
     await p.fill('#pin','00000000');await p.click('#pair button');await p.waitForSelector('#workspace');
     check(await p.inputValue('#tags')===''&&await p.inputValue('#folderName')===''&&await p.locator('#folderForm').isHidden(),
      'new session must not silently inherit previous tags or folder form');
    }
   }
   check(errors.length===0,'no unhandled error '+errors.join(', '));
   await p.close();
  }
  assert.equal(problems,0);
  console.log('PC connection recovery, single submission and fresh form state on a new connection passed');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
