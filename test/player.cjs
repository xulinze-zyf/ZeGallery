const {chromium}=require('playwright'),fs=require('fs'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const temp=path.resolve(process.argv[2]||'scratch'),errs=[],base='https://shiguang.invalid/';
 const page=await b.newPage({viewport:{width:390,height:816},isMobile:true,hasTouch:true});
 try{
  page.on('pageerror',e=>{console.error(e.message);errs.push(e.message)});
  page.setDefaultTimeout(4500);
  const html=fs.readFileSync(path.join(__dirname,'../assets/player.html'),'utf8');
  const clip=fs.readFileSync(path.join(temp,'clip18.mp4'));
  await page.route(base+'**',route=>{
   if(route.request().url()===base)return route.fulfill({contentType:'text/html;charset=utf-8',body:html.replace("default-src 'none';","default-src 'none'; media-src 'self';")});
   const range=route.request().headers().range;
   if(!range)return route.fulfill({body:clip,contentType:'video/mp4'});
   const start=Number(range.split('=')[1].split('-')[0]);
   return route.fulfill({status:206,headers:{'content-type':'video/mp4','content-range':'bytes '+start+'-'+(clip.length-1)+'/'+clip.length,'accept-ranges':'bytes'},body:clip.subarray(start)});
  });
  await page.addInitScript(()=>{
   let desired=true,drag=false,r=1,fast=false;
   window.ops=[];
   const sync=()=>{
    if(!window.clip||!clip.duration)return;
    playState(clip.currentTime*1000,clip.duration*1000,!clip.paused,clip.ended,r,clip.loop,fast);
   };
   window.Deck={
    ready(){
     window.clip=document.createElement('video');clip.muted=true;clip.playsInline=true;
     clip.style.cssText='position:absolute;left:0;top:0;object-fit:fill;pointer-events:none';
     document.body.prepend(clip);
     initialize('本地视频 01.mp4',false,.5,1);
     clip.onloadedmetadata=()=>{videoSize(clip.videoWidth,clip.videoHeight);clip.play().then(sync)};
     clip.ontimeupdate=clip.onseeked=clip.onpause=clip.onplay=sync;
     clip.src='/test.mp4';
    },
    frame(w,h,x,y){
     window.frameNow=[w,h,x,y];clip.style.width=w*100+'%';clip.style.height=h*100+'%';
     clip.style.left=((1-w)*.5+x)*100+'%';clip.style.top=((1-h)*.5+y)*100+'%';
    },
    action(a,n){
     ops.push([a,n]);
     if(a==='rotate'||a==='exit')return;
     if(a==='preview'){
      const c=document.createElement('canvas');c.width=160;c.height=90;
      c.getContext('2d').drawImage(clip,0,0,160,90);
      framePreview(n,c.toDataURL('image/jpeg').split(',')[1]);return;
     }
     if(a==='toggle')desired=!desired;
     if(a==='drag')drag=!!n;
     if(a==='seek'){clip.currentTime=n/1000;drag=false}
     if(a==='rate')r=n;
     if(a==='hold')fast=!!n;
     if(a==='volume')clip.volume=n;
     if(a==='loop')clip.loop=!clip.loop;
     clip.playbackRate=fast?2:r;
     if(desired&&!drag&&!clip.ended)clip.play().then(sync).catch(()=>{});else clip.pause();
     sync();
    }
   };
  });
  await page.goto(base);
  await page.waitForFunction(()=>loaded&&playing&&clip.currentTime>0);
  const tap=sel=>page.locator(sel).tap(),evalp=fn=>page.evaluate(fn),wait=ms=>page.waitForTimeout(ms);
  const cdp=await page.context().newCDPSession(page);
  const touch=(type,list=[])=>cdp.send('Input.dispatchTouchEvent',{type,touchPoints:list.map(([x,y],i)=>({id:i+1,x,y}))});
  const start=(x,y)=>touch('touchStart',[[x,y]]),move=(x,y)=>touch('touchMove',[[x,y]]),end=()=>touch('touchEnd');
  const drag=async(x,y,X,Y)=>{await start(x,y);for(let i=1;i<=5;i++)await move(x+(X-x)*i/5,y+(Y-y)*i/5);await end()};
  const twice=async(x,y)=>{await page.touchscreen.tap(x,y);await wait(50);await page.touchscreen.tap(x,y);await wait(60)};
  await page.touchscreen.tap(190,350);await tap('#toggle');await wait(380);
  assert(await evalp(()=>clip.paused&&!body.classList.contains('hide')),'pending tap hid paused controls');
  const at=await evalp(()=>clip.currentTime);
  await twice(330,355);assert(Math.abs(await evalp(()=>clip.currentTime)-at-10)<.35);
  await twice(35,400);assert(Math.abs(await evalp(()=>clip.currentTime)-at)<.35);
  await tap('#plus');await tap('#plus');await tap('#minus');assert(Math.abs(await evalp(()=>clip.currentTime)-at-10)<.35);
  await drag(75,385,207,375);assert(await evalp(()=>clip.currentTime>22&&clip.paused));
  const prior=await evalp(()=>clip.currentTime);
  await page.mouse.move(65,360);await page.mouse.down();await page.mouse.move(90,360);
  await cdp.send('Input.dispatchMouseEvent',{type:'mouseReleased',x:150,y:360,button:'left',buttons:0,clickCount:1});
  await wait(80);
  assert(Math.abs(await evalp(()=>clip.currentTime)-(prior+85/390*46))<.2,'swipe missed release position');
  const rail=await page.locator('#rail').boundingBox(),y=rail.y+19;
  await start(rail.x+rail.width*.25,y);await move(rail.x+rail.width*.25,y-68);
  await move(rail.x+rail.width*.75,y-68);assert.match(await page.locator('#hud').textContent(),/精细/);
  await page.waitForSelector('#framePreview');
  await end();await wait(60);assert(Math.abs(await evalp(()=>clip.currentTime)-16.1)<.23);
  assert(await evalp(()=>$('framePreview').hidden&&!$('framePreview').getAttribute('src')));
  const pos=await evalp(()=>clip.currentTime);
  await start(rail.x+3,y);await touch('touchCancel');assert(Math.abs(await evalp(()=>clip.currentTime)-pos)<.12);
  await tap('#speed');
  assert.equal(await page.locator('.rates button').count(),10);
  await tap('[data-rate="0.25"]');assert(await evalp(()=>clip.paused&&clip.playbackRate===.25));
  await tap('#toggle');await page.waitForFunction(()=>playing);
  const slow=await page.evaluate(async()=>{
   const t=performance.now(),at=clip.currentTime;
   await new Promise(r=>setTimeout(r,1250));
   return (clip.currentTime-at)*1000/(performance.now()-t);
  });
  assert(Math.abs(slow-.25)<.065,'quarter speed measured '+slow);
  await start(155,345);await wait(505);assert.equal(await evalp(()=>clip.playbackRate),2);
  await end();assert(await evalp(()=>clip.playbackRate===.25&&$('speed').textContent==='0.25×'));
  console.log('Measured playback rate',slow.toFixed(3),'and verified 2x hold returns to 0.25x');
  await tap('#toggle');
  await tap('#speed');await tap('[data-rate="1.5"]');assert(await evalp(()=>clip.paused&&clip.playbackRate===1.5));
  await twice(194,385);await page.waitForFunction(()=>playing);
  await start(155,345);await wait(505);assert.equal(await evalp(()=>clip.playbackRate),2);
  await end();assert.equal(await evalp(()=>clip.playbackRate),1.5);
  await start(155,345);await wait(490);await touch('touchCancel');assert.equal(await evalp(()=>clip.playbackRate),1.5);
  console.log('Local MP4 played in Chromium with test bridge. Double taps, swipe seek, fine scrub, cancellation, speed and hold release passed');
  await drag(60,396,60,288);assert(await evalp(()=>brightness>.6&&brightness<=1));
  await drag(329,360,329,544);assert(await evalp(()=>clip.volume<.85&&clip.volume===volume));
  await tap('#lock');assert(await evalp(()=>locked));const before=await evalp(()=>ops.length);
  await twice(339,369);await drag(43,330,262,330);assert.equal(await evalp(()=>ops.length),before);
  await tap('#unlock');await tap('#more');await tap('#loop');assert(await evalp(()=>clip.loop));
  await tap('#toggle');await tap('#fit');
  assert(await evalp(()=>frameNow[0]>3&&Math.abs(frameNow[1]-1)<.005));
  assert(await evalp(()=>canPan()&&$('hud').textContent.includes('进度条')));
  await tap('#more');assert(await evalp(()=>$('panel').textContent.includes('当前画面超出屏幕')));
  await evalp(()=>back());assert(await evalp(()=>mode==='fill'&&$('shade').hidden));
  await drag(100,400,290,399);assert(await evalp(()=>frameNow[2]>.3));
  await tap('#fit');assert(await evalp(()=>Math.abs(frameNow[0]-1)<.005&&frameNow[1]<.3&&frameNow[2]===0));
  await tap('#fit');await evalp(()=>back());assert(await evalp(()=>mode==='fit'&&!canPan()));
  await evalp(()=>{window.saveVideo=[videoW,videoH];videoSize(innerWidth,innerHeight);fit('fill')});
  assert(await evalp(()=>!canPan()&&!$('hud').textContent.includes('可拖动画面')));
  await evalp(()=>{fit('fit');videoSize(...saveVideo)});
  await touch('touchStart',[[155,350],[235,350]]);
  await touch('touchMove',[[85,350],[305,350]]);
  await end();assert(await evalp(()=>zoom>2.5&&zoom<2.9&&mode==='manual'));
  await evalp(()=>back());assert(await evalp(()=>zoom===1&&mode==='fit'));
  const rotPos=await evalp(()=>clip.currentTime);
  await tap('#rotate');assert.deepEqual(await evalp(()=>ops[ops.length-1]),['rotate',0]);
  await page.setViewportSize({width:816,height:390});await wait(250);
  assert(await evalp(()=>frameNow[0]<1&&Math.abs(frameNow[1]-1)<.001&&mode==='fit'&&clip.paused));
  assert(Math.abs(await evalp(()=>clip.currentTime)-rotPos)<.16);
  await tap('#speed');await tap('[data-rate="0.75"]');assert.equal(await evalp(()=>clip.playbackRate),.75);
  await tap('#more');await tap('#auto');assert.deepEqual(await evalp(()=>ops[ops.length-1]),['rotate',-1]);
  for(const [width,height] of [[320,568],[568,320],[390,816]]){
   await page.setViewportSize({width,height});await wait(100);
   assert(await evalp(()=>document.querySelector('#tools').scrollWidth<=document.querySelector('#tools').clientWidth));
   assert(await evalp(()=>{
    const line=document.getElementById('timeline');line.style.gap='0px';
    const rail=document.getElementById('rail').getBoundingClientRect();
    const left=document.getElementById('now').getBoundingClientRect(),right=document.getElementById('total').getBoundingClientRect();
    line.style.removeProperty('gap');return rail.left-left.right>12&&right.left-rail.right>12&&rail.width>100;
   }),'knob covers the time labels on a WebView without flex gap');
   await tap('#speed');
   assert(await evalp(()=>Array.from(document.querySelectorAll('.rates button')).every(n=>n.scrollWidth<=n.clientWidth&&n.getBoundingClientRect().bottom<=innerHeight)));
   await tap('[data-rate="0.25"]');assert.equal(await evalp(()=>clip.playbackRate),.25);
  }
  await tap('#toggle');await wait(3590);assert(await evalp(()=>body.classList.contains('hide')));
  await page.touchscreen.tap(205,322);await wait(380);assert(!await evalp(()=>body.classList.contains('hide')));
  const problems=[];
  await page.touchscreen.tap(194,366);
  await evalp(()=>clip.pause());await wait(380);
  if(await evalp(()=>body.classList.contains('hide')))problems.push('late single tap hid controls after playback interruption');
  await evalp(()=>{show();cmd('toggle')});
  await page.waitForFunction(()=>!playing);
  const track=await page.locator('#rail').boundingBox(),row=track.y+track.height/2;
  const seekTo=async(a,b,x)=>{
   await start(a,row);await move(b,row);await move(x,row);await end();await wait(50);
   return evalp(()=>clip.currentTime);
  };
  const left=await seekTo(track.x+70,3,track.x+8);
  const right=await seekTo(track.x+track.width-70,387,track.x+track.width-8);
  const length=await evalp(()=>clip.duration);
  if(Math.abs(left-8/track.width*length)>.3)problems.push('rail drift at left edge '+left.toFixed(2));
  if(Math.abs(right-(1-8/track.width)*length)>.3)problems.push('rail drift at right edge '+right.toFixed(2));
  await evalp(()=>{ops.length=0;show()});
  await page.touchscreen.tap(321,310);await start(321,310);await touch('touchCancel');
  await page.touchscreen.tap(321,310);await wait(360);
  if(await evalp(()=>ops.some(([op])=>op==='seek')))problems.push('cancelled tap became a double-tap seek');
  await evalp(()=>show());assert.deepEqual(problems,[]);
  console.log('Rail drag past both ends, cancelled double tap and interrupted playback controls passed');
  await tap('#back');assert.deepEqual(await evalp(()=>ops[ops.length-1]),['exit',0]);
  assert.deepEqual(errs,[]);
  console.log('App brightness and volume, lock, loop, fill, aspect, pan, pinch, rotation layout, narrow screens and auto-hide passed');
 }catch(e){
  console.error(await page.evaluate(()=>JSON.stringify([document.body.innerText.slice(0,250),ops.slice(-7)])));
  await page.screenshot({path:path.join(temp,'clip-failure.png')});throw e;
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
