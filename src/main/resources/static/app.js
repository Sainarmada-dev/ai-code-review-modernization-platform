"use strict";
const $ = id => document.getElementById(id);
let report = null, selected = {};
const sample = 'import java.security.MessageDigest;\nclass Demo {\n  String password = "example-only";\n  boolean active(String s) { return s == "YES"; }\n  void hash() throws Exception { MessageDigest.getInstance("MD5"); }\n  long threadId() { return Thread.currentThread().getId(); }\n}';
const make = (tag, text, cls) => { const n=document.createElement(tag); if(text!==null)n.textContent=text; if(cls)n.className=cls; return n; };
function resetUpload() {
  selected={}; $("upload").value=""; $("upload-names").textContent="";
  $("source").disabled=false; $("filename").disabled=false; $("file-count").textContent="1 file";
}
$("demo").addEventListener("click",()=>{resetUpload();$("filename").value="Demo.java"; $("source").value=sample;});
$("upload").addEventListener("change",async()=>{
  const files=Array.from($("upload").files); selected={}; $("error").textContent="";
  if(!files.length){resetUpload();return;}
  if(files.length>100 || files.some(f=>!f.name.endsWith(".java")||f.size>250000) || files.reduce((a,f)=>a+f.size,0)>2000000 || new Set(files.map(f=>f.name)).size!==files.length) {
    resetUpload();$("error").textContent="Choose up to 100 distinct Java files, each under 250 KB (2 MB total).";return;
  }
  $("scan").disabled=true;
  try{selected=Object.fromEntries(await Promise.all(files.map(async f=>[f.name,await f.text()])));$("source").disabled=true;$("filename").disabled=true;
    $("file-count").textContent=files.length+" files"; $("upload-names").textContent=files.map(f=>f.name).join(", ");
  }catch(e){resetUpload();$("error").textContent="Could not read selected files.";}finally{$("scan").disabled=false;}
});
function entry(f, task=false){
  const node=make("article",null,"entry"), head=make("div",null,"entry-head");
  head.append(make("span",f.severity,"severity "+f.severity),make("strong",f.rule));
  node.append(head);
  if(task){node.append(make("p",f.recommendation),make("p","Verify: "+f.verification),make("code",f.occurrences+" occurrence(s)"));}
  else{node.append(make("code",f.file+":"+f.line),make("p",f.message),make("p","Fix: "+f.remediation));}
  return node;
}
function renderFindings(){
  const box=$("findings");box.replaceChildren();if(!report)return;
  const filtered=report.review.findings.filter(f=>$("filter").value==="ALL"||f.severity===$("filter").value);
  $("result-count").textContent=filtered.length+" shown";
  if(!filtered.length)box.append(make("p","No findings in this view.","muted"));
  filtered.forEach(f=>box.append(entry(f)));
}
function render(data){
  report=data;
  $("files").textContent=data.review.files; $("total").textContent=data.review.findings.length;
  $("high").textContent=data.plan.severityCounts.HIGH||0; $("parse").textContent=data.review.parseErrors;
  $("gate").textContent="Gate: "+data.plan.gate; $("gate").className="status "+data.plan.gate.toLowerCase();
  $("plan").replaceChildren();data.plan.tasks.forEach(t=>$("plan").append(entry(t,true)));if(!data.plan.tasks.length)$("plan").append(make("p","No remediation tasks.","muted"));
  $("ai-status").textContent=data.advice.status; $("advisory").replaceChildren();
  $("advisory").append(make("p",data.advice.text || "No model suggestions. Deterministic review remains available."));
  data.advice.actions.forEach(a=>{const n=make("article",null,"entry");n.append(make("strong",a.rule),make("p",a.recommendation),make("p","Verify: "+a.verification));$("advisory").append(n);});
  $("export").disabled=false;renderFindings();
}
$("filter").addEventListener("change",renderFindings);
$("scan").addEventListener("click",async()=>{
  const files=Object.keys(selected).length?selected:{[$("filename").value.trim()]:$("source").value};
  $("error").textContent="";
  if(!Object.values(files).every(s=>s.trim())){$("error").textContent="Enter Java source or select Java files.";return;}
  $("scan").disabled=true;$("scan").textContent="Reviewing…";$("demo").disabled=true;$("upload").disabled=true;
  try {
    const response=await fetch("/api/v1/review",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({files,ai:$("ai").checked})});
    if(!response.ok){let error;try{error=await response.json();}catch{}throw Error(error?.error||"Review request failed ("+response.status+").");}
    render(await response.json());
  }catch(e){$("error").textContent=e.message;}
  finally{$("scan").disabled=false;$("scan").textContent="Run code review →";$("demo").disabled=false;$("upload").disabled=false;}
});
$("export").addEventListener("click",()=>{
  if(!report)return;const url=URL.createObjectURL(new Blob([JSON.stringify(report,null,2)],{type:"application/json"}));
  const a=make("a",null);a.href=url;a.download="review-report.json";a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
});
