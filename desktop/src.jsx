import React, {useEffect, useState} from 'react'
import {createRoot} from 'react-dom/client'
import {invoke, isTauri} from '@tauri-apps/api/core'
import './style.css'

const time = ms => new Date(ms).toLocaleTimeString()
const value = (v,unit='') => typeof v === 'number' && Number.isFinite(v) ? v+unit : '—'
const series = [['wifiDbm','Wi-Fi','#65f1bf'],['lteRsrp','LTE','#87bfff'],['nrRsrp','5G NR','#ffba73']]
function decode(text){
  const rows=JSON.parse(text)
  if(!Array.isArray(rows)||rows.length>5000||rows.some(r=>!r||!Number.isFinite(r.timeMs)||
      !['test','sample','event'].includes(r.kind)||Object.values(r).some(v=>v!==null&&typeof v==='object')))
    throw Error()
  return rows.sort((a,b)=>a.timeMs-b.timeMs)
}
async function snapshot(token,signal){
  if(isTauri())return invoke('snapshot',{token})
  const res=await fetch('/v1/export.json',{headers:{Authorization:'Bearer '+token},signal,redirect:'error',cache:'no-store'})
  if(!res.ok)throw Error()
  return res.text()
}

function Chart({samples}){
  const window=samples.slice(-90)
  return <section>
    <header><h2>Signal history</h2><small>Last {window.length} readings · dBm</small></header>
    <div className="legend">{series.map(([key,label,c])=><span key={key} style={{color:c}}>● {label}　{value(window.at(-1)?.[key])}</span>)}</div>
    <svg viewBox="0 0 860 215" role="img" aria-label="Signal strength by sample">
      {[-40,-70,-100,-130].map((n,i)=><g key={n}><text x="0" y={30+i*48}>{n}</text><path d={'M48 '+(25+i*48)+'h810'} stroke="#244349"/></g>)}
      {series.map(([key,,color])=>window.map((r,i)=>{
        if(!Number.isFinite(r[key]))return null
        const x=j=>48+j*804/Math.max(window.length-1,1), y=v=>Math.max(4,Math.min(205,25-(v+40)*1.6))
        const prev=window[i-1]
        return <g key={key+i}>{Number.isFinite(prev?.[key])&&r.timeMs-prev.timeMs<12000&&
          <line x1={x(i-1)} x2={x(i)} y1={y(prev[key])} y2={y(r[key])} stroke={color} strokeWidth="2.5"/>}
          <circle cx={x(i)} cy={y(r[key])} r="3" fill={color}><title>{time(r.timeMs)} · {r[key]} dBm</title></circle></g>
      }))}
    </svg>
  </section>
}
function App(){
  const [token,connect]=useState(''), [rows,show]=useState([]), [status,set]=useState('Offline')
  useEffect(()=>{
    if(!token)return
    const ctrl=new AbortController()
    let timer
    async function poll(){
      try{
        const data=decode(await snapshot(token,ctrl.signal))
        if(ctrl.signal.aborted)return
        show(data);set('Connected via USB')
        timer=setTimeout(poll,3000)
      }catch{if(!ctrl.signal.aborted){set('Disconnected · Check the bridge and session token');connect('');show([])}}
    }
    poll()
    return ()=>{ctrl.abort();clearTimeout(timer)}
  },[token])
  const samples=rows.filter(r=>r.kind==='sample'), latest=samples.at(-1)||{}
  const tests=rows.filter(r=>r.kind==='test').reverse(), events=rows.filter(r=>r.kind==='event').reverse()
  return <main>
    <header><h1><b>➤</b> SignalPilot</h1><small>{status}</small></header>
    <section>{token?<button onClick={()=>{connect('');show([]);set('Offline')}}>Disconnect</button>:
      <form onSubmit={e=>{e.preventDefault();connect(e.target.secret.value);e.target.reset();show([]);set('Connecting…')}}>
        <input type="password" required name="secret" placeholder="Session token" autoComplete="off" pattern={'[a-zA-Z0-9_\\-]{43}'} aria-label="Session token"/>
        <button>Connect</button>
        <label>Open JSON<input type="file" hidden accept=".json" onChange={async e=>{
          const f=e.target.files[0];e.target.value=''
          if(!f)return
          try{if(f.size>2000000)throw Error();show(decode(await f.text()));set('Offline · Imported')}
          catch{show([]);set('Choose a SignalPilot JSON export under 2 MB')}
        }}/></label>
      </form>}
      {!token&&<p>On your phone, open Dev → Start local API → Token. Forward USB port 8765 or open an exported session.</p>}
    </section>
    <div className="metrics">{[['Signal health',value(latest.score,' / 100')],['Route',latest.route||'—'],['Radio',latest.radioMode||'—'],['Updated',latest.timeMs?time(latest.timeMs):'—']].map(([l,v])=><section key={l}><small>{l}</small><strong>{v}</strong></section>)}</div>
    <Chart samples={samples}/>
    <div className="details"><section><h2>Recent tests</h2>{tests.length===0&&<p>No recorded tests</p>}
      {tests.slice(0,8).map((r,i)=><p key={i}>{time(r.timeMs)}　↓ {value(r.downMbps,' Mbps')}　↑ {value(r.upMbps,' Mbps')}　{value(r.latencyMs,' ms')}</p>)}</section>
    <section><h2>Network events</h2>{events.length===0&&<p>No recorded changes</p>}
      {events.slice(0,8).map((r,i)=><p key={i}>{time(r.timeMs)}　{r.event}</p>)}</section></div>
  </main>
}
createRoot(document.getElementById('root')).render(<App/>)
