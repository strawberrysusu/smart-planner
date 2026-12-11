// Local showcase only: never included in the production Vite build or Spring JAR.
import { createRequire } from 'node:module'
import { pathToFileURL, fileURLToPath } from 'node:url'
import { seed, people, backend } from './sample.mjs'
const root = fileURLToPath(new URL('../frontend/',import.meta.url)); const {preview}=await import(pathToFileURL(createRequire(new URL('../frontend/package.json',import.meta.url)).resolve('vite')))
const origin='http://127.0.0.1:18348'
const landing=`<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>pentask · 로컬 미리보기</title><style>*{box-sizing:border-box}body{margin:0;min-height:100svh;display:grid;place-items:center;background:#f1f2ef;color:#202722;font:16px/1.6 system-ui,sans-serif}main{width:min(420px,90vw);padding:32px;border:1px solid #d3d8d2;background:white;border-radius:20px}small{color:#376451}h1{font-size:27px;margin:.5rem 0}p{color:#59635e}button{border:0;background:#1a201c;color:white;padding:14px 18px;border-radius:99px;font-weight:650;cursor:pointer;width:100%}a{color:#3c6152}</style><main><small>pentask / 스마트 플래너</small><h1>캘린더 미리보기</h1><p>예시 일정으로 디자인을 살펴보세요. 여기에서 바꾼 내용은 이 Mac에만 저장되고 AWS에는 반영되지 않아요.</p><form method="post" action="/preview/enter"><button>샘플 캘린더 열기</button></form><p><a href="/">일반 로그인 화면</a></p></main></html>`
await seed()
const plugin={name:'loopback-showcase',configurePreviewServer(v){v.middlewares.use(async(req,res,next)=>{
 const url=req.url?.split('?')[0]; if(req.headers.host!=='127.0.0.1:18348'){res.writeHead(403).end();return}
 if(url!=='/preview'&&url!=='/preview/enter') return next()
 res.setHeader('Cache-Control','no-store');res.setHeader('X-Frame-Options','DENY')
 try{
   if(url==='/preview'&&req.method==='GET'){
     const state=await fetch(backend+'/api/auth/me',{headers:{cookie:req.headers.cookie||'','X-Planner-Background':'1'}})
     if(state.ok){res.writeHead(302,{Location:'/'}).end();return}
     res.writeHead(200,{'Content-Type':'text/html; charset=utf-8'}).end(landing);return
   }
   if(url==='/preview/enter'&&req.method==='POST'&&req.headers.origin===origin){
     const {email,password}=people[0];const r=await fetch(backend+'/api/auth/login',{method:'POST',headers:{'X-Requested-With':'fetch','Content-Type':'application/json'},body:JSON.stringify({email,password})});
     if(!r.ok){res.writeHead(r.status,{'Content-Type':'text/plain; charset=utf-8'}).end('로컬 샘플 계정 로그인에 실패했습니다. 잠시 뒤 다시 열어 주세요.');return}
     res.writeHead(303,{Location:'/','Set-Cookie':r.headers.getSetCookie()}).end();return
   }
   res.writeHead(405).end()
 }catch{res.writeHead(503,{'Content-Type':'text/plain; charset=utf-8'}).end('로컬 미리보기 서버를 다시 시작해 주세요.')}
})}}
await preview({root,configFile:false,plugins:[plugin],preview:{host:'127.0.0.1',port:18348,strictPort:true,proxy:{'/api':backend}}});console.log(origin+'/preview')
