// Plays Google: runs the real Code.gs with a pretend mailbox. Used by the attack tests and, with the real relay, by the phone tests.
const fs=require('fs'),cr=require('crypto'),vm=require('vm'),cp=require('child_process'),path=require('path');
const sg=b=>[...b].map(x=>x>127?x-256:x),un=a=>Buffer.from(a.map(x=>x&255));
exports.make=(box,props,o={})=>{
  const sent=[],asked=[],trig=[],log=[];let now=o.now||(()=>Date.now());
  class D extends Date{constructor(...a){a.length?super(...a):super(now())}static now(){return now()}}
  const P={getProperty:k=>k in props?props[k]:null,setProperty:(k,v)=>{if(typeof v!='string')throw Error('string');if(v.length>9000)throw Error('too big');props[k]=v},setProperties:x=>Object.assign(props,x),deleteAllProperties:()=>{for(const k in props)delete props[k]}};
  const ctx={Date:D,console:{log:x=>log.push(x)},PropertiesService:{getScriptProperties:()=>P},LockService:{getScriptLock:()=>({tryLock:()=>true,releaseLock(){}})},
   ScriptApp:{getProjectTriggers:()=>trig.slice(),deleteTrigger:t=>trig.splice(trig.indexOf(t),1),newTrigger:f=>({timeBased:()=>({everyMinutes:n=>({create:()=>trig.push({f,n})})})})},
   Utilities:{DigestAlgorithm:{SHA_256:1},Charset:{UTF_8:1},computeDigest:(_,s)=>sg(cr.createHash('sha256').update(s,'utf8').digest()),computeHmacSha256Signature:(v,k)=>sg(cr.createHmac('sha256',un(k)).update(un(v)).digest()),getUuid:()=>cr.randomUUID(),newBlob:s=>({getBytes:()=>sg(Buffer.from(s,'utf8'))}),base64Encode:a=>un(a).toString('base64'),formatDate:(d,z,f)=>new Intl.DateTimeFormat('en-GB',{timeZone:z,hour:'numeric',hourCycle:'h23'}).format(d)},
   Gmail:{Users:{Messages:{list:(me,q)=>{asked.push(q.q);const m=/^subject:"(.+)" after:(\d+)$/.exec(q.q);const l=box().filter(x=>!x.spam&&x.subject.includes(m[1])&&x.time/1000>=+m[2]).sort((a,b)=>b.time-a.time).slice(0,q.maxResults);return l.length?{messages:l.map(x=>({id:x.id}))}:{}},
     get:(me,id,q)=>{if(q.format!='metadata')throw Error('opened a whole email');const x=box().find(x=>x.id==id);asked.push(id);return{internalDate:''+x.time,snippet:x.text,payload:{headers:[...(x.auth||[]).map(v=>({name:'Authentication-Results',value:v})),...[].concat(x.from).map(v=>({name:'From',value:v})),{name:'Subject',value:x.subject}]}}}}}},
   UrlFetchApp:{fetch:(u,q)=>{if(!u.startsWith('https://ntfy.sh/gallamail'))throw Error('left the allowed address');let code=200;if(o.down&&o.down())code=429;else if(o.real){code=+cp.execFileSync('curl',['-s','-o','/dev/null','-w','%{http_code}','-H','X-Firebase: no','--data-binary','@-',u],{input:q.payload})}if(code==200)sent.push([u,q.payload]);return{getResponseCode:()=>code}}}};
  vm.createContext(ctx);vm.runInContext(fs.readFileSync(path.join(__dirname,o.src||'../gmail/Code.gs'),'utf8'),ctx);
  return{ctx,sent,asked,trig,log,props};
};
exports.S='Transaction with Bank of Maharashtra';
exports.ok=(d='mahabank.co.in')=>[`mx.google.com;\r\n       dkim=pass header.i=@${d} header.s=s1 header.b=abc;\r\n       spf=pass (google.com: domain of alerts@${d} designates 1.2.3.4 as permitted sender) smtp.mailfrom=alerts@${d};\r\n       dmarc=pass (p=REJECT sp=REJECT dis=NONE) header.from=${d}`];
exports.line=(n,x='')=>`Dear Customer, Your A/c No xx 1234 credited by INR ${n} on 24-DEC-2026${x}. Never share your OTP or password with anyone.`;
if(require.main===module){ // phones: node gmail.js STATE start | node gmail.js STATE check RUPEES|fake|hello
  const [,,f,cmd,a]=process.argv,st=fs.existsSync(f)?JSON.parse(fs.readFileSync(f)):{props:{},box:[]};
  if(cmd=='check'&&a){const t=Date.now();st.box.push({id:cr.randomBytes(8).toString('hex'),time:t,subject:exports.S,from:'Bank of Maharashtra <alerts@mahabank.co.in>',auth:a=='fake'?['mx.google.com; dkim=pass header.i=@evil.com; spf=pass smtp.mailfrom=x@evil.com; dmarc=fail header.from=mahabank.co.in']:exports.ok(),text:exports.line(a=='fake'?'9999.00':a+'.00')})}
  const noon=new Date();const g=exports.make(()=>st.box,st.props,{real:true,src:'Code.gs'});g.ctx.OPEN=0;g.ctx.CLOSE=24;g.ctx[cmd]();fs.writeFileSync(f,JSON.stringify(st));console.log(cmd=='start'?st.props.code:'sent '+g.sent.length+' '+g.log.join(' | '));
}
