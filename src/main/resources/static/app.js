let ME=null,current='dashboard',cache={};
const NAV=[
 ['Overview',[['dashboard','▦','Dashboard'],['graphs','📈','Graphs & Analytics'],['reports','📋','Reports']]],
 ['Network',[['hierarchy','🌳','Hierarchy'],['pmt','🔌','PMT / Transformer']]],
 ['Consumers & Meters',[['customers','👥','Customers'],['meters','⚡','Meters'],['sco_mco','🔁','SCO / MCO'],['alarms','🚨','Alarms & Mute']]],
 ['UDIL & Operations',[['udil_profiles','🔗','UDIL Profiles'],['operations','🎛','Operations / DCO-RCO'],['parameterization','⚙','Parameterization'],['load_management','📉','Load Management']]],
 ['System',[['users','👤','Users & Roles'],['groups','🌳','Hierarchy Groups C/M/R/N'],['audit','🧾','Audit Trail'],['logs','📜','System Logs'],['exports','⬇','Exports']]]];
const TITLES={dashboard:'Dashboard',hierarchy:'Organization Hierarchy',customers:'Customer Management',meters:'Meter Management',udil_profiles:'UDIL Profile Management',operations:'Meter Operations',parameterization:'Meter Parameterization',load_management:'Load Management',sco_mco:'SCO / MCO',pmt:'PMT / Transformer',graphs:'Graphs & Analytics',reports:'Reports & Export',alarms:'Alarms & Mute',users:'Users, Roles & Permissions',groups:'Hierarchy Management — C_GROUP / M_GROUP / R_GROUP / N_GROUP',audit:'Audit Trail',logs:'System Logs',exports:'Export History'};
async function api(path,opt={}){const r=await fetch(path,{headers:{'Content-Type':'application/json'},...opt});const t=await r.text();let d;try{d=JSON.parse(t)}catch{d={raw:t}}if(!r.ok)throw new Error(d.error||t||r.status);return d}
function esc(v){return String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function toast(m){const t=document.getElementById('toast');t.textContent=m;t.classList.add('show');setTimeout(()=>t.classList.remove('show'),4200)}
function perm(mod,act='read'){return ME?.permissions?.[mod]?.[act]}
async function login(){try{ME=await api('/api/login',{method:'POST',body:JSON.stringify({login_code:loginCode.value,username:u.value,password:p.value})});showApp()}catch(e){loginErr.textContent=e.message}}
async function logout(){await api('/api/logout',{method:'POST'});location.reload()}
function showApp(){loginEl();document.getElementById('app').classList.remove('hidden');buildNav();welcomeUser.textContent=ME.full_name;document.getElementById('userChip').textContent=ME.username+' • '+ME.role;loadPanes();go('dashboard')}
async function loadPanes(){try{const h=await api('/api/data/hierarchy?limit=200');treePane.innerHTML=h.rows.slice().sort((a,b)=>({DISCO:0,CIRCLE:1,DIVISION:2,SUBDIVISION:3,GRID:4,FEEDER:5,PMT:6}[a.level]??9)-({DISCO:0,CIRCLE:1,DIVISION:2,SUBDIVISION:3,GRID:4,FEEDER:5,PMT:6}[b.level]??9)||String(a.code).localeCompare(String(b.code))).map(r=>`<div class="tree-node" style="margin-left:${({DISCO:0,CIRCLE:1,DIVISION:2,SUBDIVISION:3,GRID:4,FEEDER:5}[r.level]||0)*14}px" onclick="go('hierarchy')"><span class="lvl">${esc(r.level)}</span> <b>${esc(r.code)}</b> ${esc(r.name)}</div>`).join('')||'No hierarchy'}catch(e){treePane.textContent=e.message}try{const c=await api('/api/data/customers?limit=100');consumerPane.innerHTML=c.rows.map(r=>`<div class="consumer-row" onclick="go('customers')"><b>${esc(r.reference_no||'')}</b><br>${esc(r.name||'')}</div>`).join('')||'No consumers'}catch(e){consumerPane.textContent=e.message}try{const a=await api('/api/data/alarms?limit=50');alarmPane.innerHTML=a.rows.map(r=>`<div class="alarm-row ${/CRITICAL|HIGH/.test(r.severity||'')?'critical':''}" onclick="go('alarms')"><b>${esc(r.msn||'')}</b> ${pill(r.severity||r.status||'')}<br>${esc(r.message||r.category||'')}</div>`).join('')||'No alarms'}catch(e){alarmPane.textContent=e.message}}
function loginEl(){document.getElementById('login').classList.add('hidden')}
function buildNav(){nav.innerHTML=NAV.map(([g,items])=>{const vis=items.filter(([m])=>perm(m)&&(ME.nav?.[m]!==false));return vis.length?`<div class="nav-group"><span>${g} ▾</span><div class="nav-drop">`+vis.map(([m,i,l])=>`<button data-m="${m}" onclick="go('${m}')">${l}</button>`).join('')+'</div></div>':''}).join('')}
function refresh(){go(current)}
async function go(m){current=m;title.textContent=TITLES[m]||m;crumb.textContent='Home / '+(TITLES[m]||m);
 document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('active',b.dataset.m===m));
 content.innerHTML='<div class="card">Loading…</div>';
 try{
  if(m==='dashboard')await dashboard();
  else if(m==='graphs')await graphs();
  else if(m==='reports')await reports();
  else if(m==='users')await usersScreen();
  else if(m==='groups')await groupsScreen();
  else if(['operations','parameterization','load_management'].includes(m))await operationScreen(m);
  else await datasetScreen(m);
 }catch(e){content.innerHTML=`<div class="card"><h3>Error</h3><p class="err">${esc(e.message)}</p></div>`}
}
function kpi(label,val,sub=''){return `<div class="card"><div class="muted">${label}</div><div class="kpi">${esc(val)}</div><div class="muted">${sub}</div></div>`}
async function dashboard(){const d=await api('/api/dashboard');cache.dashboard=d;
 udilBadge.textContent=d.udil_profile?('UDIL: '+d.udil_profile.name+' • '+(d.udil_profile.last_test_status||'not tested')):'No UDIL profile';
 udilBadge.className='badge '+(d.udil_profile?.last_test_status==='OK'?'':'bad');
 const max=Math.max(...d.load_trend.map(x=>+x.peak_kw||0),1);
 content.innerHTML=`<div class="grid">${kpi('Total Meters',d.meters)}${kpi('Customers',d.customers)}${kpi('Live Meters',d.live_meters)}${kpi('Active Alarms',d.active_alarms)}${kpi('Pending Operations',d.pending_operations)}${kpi('PMTs',d.pmts)}</div>
 <div class="grid"><div class="card"><h3>Load Trend (14 days)</h3>${d.load_trend.slice().reverse().map(x=>`<div class="bar-row"><span>${esc(x.day)}</span><div class="bar"><i style="width:${(+x.peak_kw/max*100)||0}%"></i></div><b>${esc(x.peak_kw)} kW</b></div>`).join('')}</div>
 <div class="card"><h3>Meters by Manufacturer</h3>${table(d.by_manufacturer)}<h3>By DDS Type</h3>${table(d.by_type)}</div></div>
 <div class="grid"><div class="card"><h3>Recent Alarms</h3>${table(d.recent_alarms,['msn','category','severity','message','status'])}</div>
 <div class="card"><h3>Recent Operations</h3>${table(d.recent_operations,['msn','service','status','status_level','created_at'])}</div></div>`}
function pill(v){const s=String(v??'');const c=/ACTIVE|LIVE|COMPLETED|OK|ON/.test(s)?'green':/CRITICAL|FAILED|OFF|MUTED/.test(s)?'red':/PENDING|QUEUED|HIGH|MEDIUM/.test(s)?'amber':'';return `<span class="pill ${c}">${esc(s)}</span>`}
function table(rows,cols){if(!rows?.length)return '<p class="muted">No data</p>';cols=cols||Object.keys(rows[0]).slice(0,9);
 return `<div class="tablewrap"><table><thead><tr>${cols.map(c=>`<th>${esc(prettyCol(c))}</th>`).join('')}</tr></thead><tbody>${rows.map(r=>`<tr>${cols.map(c=>`<td>${/status|severity|live/.test(c)?pill(r[c]):esc(fmt(r[c]))}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`}
function prettyCol(c){return String(c).replace(/_/g,' ').replace(/\b\w/g,x=>x.toUpperCase()).replace(/\bMsn\b/g,'MSN').replace(/\bId\b/g,'ID').replace(/\bUdil\b/g,'UDIL').replace(/\bDds\b/g,'DDS').replace(/\bPmt\b/g,'PMT').replace(/\bKw\b/g,'kW')}
function fmt(v){if(v==null)return '';if(typeof v==='string'&&v.includes('T'))return v.replace('T',' ').slice(0,19);return v}
function toolbar(dataset,extra=''){return `<div class="card"><div class="toolbar">
 <div><label>Search<input id="q" placeholder="MSN, name, reference, status…"></label></div>
 <div><label>Date from<input id="from" type="date"></label></div><div><label>Date to<input id="to" type="date"></label></div>
 <button class="primary" onclick="loadDataset('${dataset}')">Search / Filter</button>${extra}
 ${perm(dataset==='readings'?'reports':dataset,'export')?`<button onclick="exportData('${dataset}','csv')">CSV</button><button onclick="exportData('${dataset}','xlsx')">Excel</button><button onclick="exportData('${dataset}','pdf')">PDF</button>`:''}
 </div><div id="datasetOut"></div></div>`}
async function datasetScreen(m){
 const map={hierarchy:'hierarchy',customers:'customers',meters:'meters',udil_profiles:'udil_profiles',sco_mco:'sco_mco',pmt:'pmt',alarms:'alarms',audit:'audit',logs:'logs',exports:'exports'};
 const ds=map[m];let extra='';
 if(m==='hierarchy'&&perm(m,'write'))extra=`<button class="primary" onclick="hierarchyForm()">+ Hierarchy</button>`;
 if(m==='customers'&&perm(m,'write'))extra=`<button class="primary" onclick="customerForm()">+ Customer</button>`;
 if(m==='meters'&&perm(m,'write'))extra=`<button class="primary" onclick="meterForm()">+ Meter via UDIL</button><button onclick="bulkMeterForm()">Bulk CSV</button>`;
 if(m==='udil_profiles'&&perm(m,'write'))extra=`<button class="primary" onclick="profileForm()">+ UDIL Profile</button>`;
 if(m==='pmt'&&perm(m,'write'))extra=`<button class="primary" onclick="pmtForm()">+ PMT</button>`;
 if(m==='sco_mco'&&perm(m,'write'))extra=`<button class="primary" onclick="scoForm()">+ SCO/MCO</button>`;
 let intro='';
 if(m==='udil_profiles')intro=`<div class="card"><h3>UDIL Profile</h3><p class="muted">Add the UDIL URL, authentication code, username and password. Secrets are stored encrypted. Test Connection obtains and stores the private key securely; it renews automatically before expiry.</p></div>`;
 if(m==='hierarchy')intro=`<div class="card"><h3>DISCO → Circle → Division → Subdivision → Grid → Feeder → PMT → Consumer</h3><div class="tree" id="tree">Loading…</div></div>`;
 content.innerHTML=intro+toolbar(ds,extra);await loadDataset(ds);
 if(m==='hierarchy'){const d=await api('/api/data/hierarchy?limit=200');tree.innerHTML=d.rows.map(r=>`<div style="margin-left:${({DISCO:0,CIRCLE:1,DIVISION:2,SUBDIVISION:3,GRID:4,FEEDER:5}[r.level]||0)*24}px"><span class="lvl">${esc(r.level)}</span> <b>${esc(r.code)}</b> ${esc(r.name)}</div>`).join('')}
}
async function loadDataset(ds){const qv=document.getElementById('q')?.value||'',f=document.getElementById('from')?.value||'',t=document.getElementById('to')?.value||'';
 const d=await api(`/api/data/${ds}?q=${encodeURIComponent(qv)}&from=${f}&to=${t}&limit=300`);cache[ds]=d.rows;
 let cols=d.columns.filter(c=>!['password_enc','auth_code_enc','private_key_enc','request_json','response_json'].includes(c)).slice(0,11);
 let html=`<p class="muted">${d.count} records</p>`;
 if(!d.rows.length)html+='<p>No data</p>';else{
  html+=`<div class="tablewrap"><table><thead><tr>${cols.map(c=>`<th>${esc(prettyCol(c))}</th>`).join('')}<th>Actions</th></tr></thead><tbody>`;
  for(const r of d.rows){html+=`<tr>${cols.map(c=>`<td>${/status|severity|live/.test(c)?pill(r[c]):esc(fmt(r[c]))}</td>`).join('')}<td>${rowActions(ds,r)}</td></tr>`}
  html+='</tbody></table></div>'}
 datasetOut.innerHTML=html}
function rowActions(ds,r){let a='';
 if(ds==='udil_profiles')a+=`<button onclick="testProfile(${r.id})">Test Connection</button> <button onclick='profileForm(${JSON.stringify(r)})'>Edit</button>`;
 if(ds==='hierarchy'&&perm('hierarchy','update'))a+=`<button onclick='hierarchyForm(${JSON.stringify(r)})'>Edit</button> `;
 if(ds==='alarms'&&perm('alarms','update'))a+=`<button onclick="ackAlarm(${r.id},false)">Ack</button> <button onclick="ackAlarm(${r.id},true)">Mute</button>`;
 if(ds==='sco_mco'&&perm('sco_mco','update'))a+=`<button onclick="completeSco(${r.id})">Complete</button>`;
 if(ds==='operations'||ds==='logs')a+=`<button onclick="refreshOp(${r.id})">Refresh Status</button>`;
 if(perm(ds,'delete')&&['hierarchy','customers','meters','pmt','udil_profiles'].includes(ds))a+=` <button class="danger" onclick="delRow('${ds}',${r.id})">Delete</button>`;
 return a}
function exportData(ds,format){const qv=document.getElementById('q')?.value||'',f=document.getElementById('from')?.value||'',t=document.getElementById('to')?.value||'';
 location.href=`/api/export/${ds}?format=${format}&q=${encodeURIComponent(qv)}&from=${f}&to=${t}`;toast('Export started: '+format.toUpperCase())}
async function delRow(ds,id){if(Date.now()>=pinOkUntil)return pinGate(()=>delRow(ds,id));if(!confirm('Delete record '+id+'?'))return;await api(`/api/data/${ds}/${id}`,{method:'DELETE'});toast('Deleted');refresh()}
async function ackAlarm(id,mute){await api(`/api/alarms/${id}/ack`,{method:'POST',body:JSON.stringify({mute})});toast(mute?'Alarm muted':'Alarm acknowledged');refresh()}
async function completeSco(id){await api(`/api/sco-mco/${id}/complete`,{method:'POST'});toast('Order completed');refresh()}
async function refreshOp(id){const r=await api(`/api/operations/${id}/refresh-status`,{method:'POST'});toast('Status level '+r.status_level+' • '+r.status);refresh()}
async function testProfile(id){if(Date.now()>=pinOkUntil)return pinGate(()=>testProfile(id));try{const r=await api(`/api/udil-profiles/${id}/test`,{method:'POST'});toast(r.message)}catch(e){toast('Test failed: '+e.message)}refresh()}

let pinOkUntil=0;
function pinGate(cb){
 if(Date.now()<pinOkUntil)return cb();
 modal('PIN Verification',`<p class="muted">Enter your PIN to continue with this sensitive action.</p>
 <label>PIN<input id="pinInput" type="password" inputmode="numeric" onkeydown="if(event.key==='Enter')verifyPin()"></label>
 <div id="pinErr" class="error"></div><button class="primary big" onclick="verifyPin()">Verify PIN</button>`);
 window._pinCb=cb;setTimeout(()=>pinInput.focus(),100);
}
async function verifyPin(){
 try{await api('/api/pin/verify',{method:'POST',body:JSON.stringify({pin:pinInput.value})});
  pinOkUntil=Date.now()+5*60*1000;closeModal();toast('PIN verified');if(window._pinCb)window._pinCb();
 }catch(e){pinErr.textContent=e.message}
}
const SENSITIVE=/\/api\/(operations|meters|hierarchy|customers|pmt|sco-mco|users|groups|udil-profiles|roles)/;
function modal(title,html){modalTitle.textContent=title;modalBody.innerHTML=html;document.getElementById('modal').classList.remove('hidden')}
function closeModal(){document.getElementById('modal').classList.add('hidden')}
function formVals(ids){const o={};ids.forEach(i=>{const e=document.getElementById(i);o[i]=e.type==='checkbox'?e.checked:e.value});return o}
async function submit(path,body,msg){if(SENSITIVE.test(path)&&Date.now()>=pinOkUntil){pinGate(()=>submit(path,body,msg));return}try{const r=await api(path,{method:'POST',body:JSON.stringify(body)});closeModal();toast(msg||'Saved');refresh();return r}catch(e){toast('Error: '+e.message);throw e}}
function hierarchyForm(r={}){modal(r.id?'Edit Hierarchy Node':'Add Hierarchy Node',`<div class="form-grid"><label>Parent ID<input id="parent_id" type="number" value="${r.parent_id||''}"></label><label>Level<select id="level"><option>DISCO</option><option>CIRCLE</option><option>DIVISION</option><option>SUBDIVISION</option><option>GRID</option><option>FEEDER</option></select></label><label>Code<input id="code" value="${esc(r.code||'')}"></label><label>Name<input id="name" value="${esc(r.name||'')}"></label></div><button class="primary big" onclick="submit('${r.id?'/api/hierarchy/'+r.id:'/api/hierarchy'}',formVals(['parent_id','level','code','name']))">Save</button>`)}
function customerForm(){modal('Add Customer',`<div class="form-grid"><label>Reference No<input id="reference_no"></label><label>Name<input id="name"></label><label>Phone<input id="phone"></label><label>Email<input id="email"></label><label>Hierarchy Node ID<input id="hierarchy_node_id" type="number"></label><label>Connection Type<select id="connection_type"><option>LT</option><option>HT</option><option>Net Metering</option><option>Prepaid</option></select></label><label>Sanctioned Load kW<input id="sanctioned_load_kw" type="number" step="0.1"></label><label>Address<input id="address"></label></div><button class="primary big" onclick="submit('/api/customers',formVals(['reference_no','name','phone','email','hierarchy_node_id','connection_type','sanctioned_load_kw','address']))">Save Customer</button>`)}
function pmtForm(){modal('Add PMT',`<div class="form-grid"><label>Code<input id="code"></label><label>Name<input id="name"></label><label>Hierarchy Node ID<input id="hierarchy_node_id" type="number"></label><label>Capacity kVA<input id="capacity_kva" type="number"></label><label>Installed kVA<input id="installed_kva" type="number"></label></div><button class="primary big" onclick="submit('/api/pmt',formVals(['code','name','hierarchy_node_id','capacity_kva','installed_kva']))">Save PMT</button>`)}
function scoForm(){modal('New SCO / MCO',`<div class="form-grid"><label>Type<select id="order_type"><option>SCO</option><option>MCO</option></select></label><label>Customer ID<input id="customer_id" type="number"></label><label>Old Meter ID<input id="old_meter_id" type="number"></label><label>New Meter ID<input id="new_meter_id" type="number"></label><label>Reason<input id="reason"></label></div><button class="primary big" onclick="submit('/api/sco-mco',formVals(['order_type','customer_id','old_meter_id','new_meter_id','reason']))">Create Order</button>`)}
function profileForm(r={}){modal(r.id?'Edit UDIL Profile':'Add UDIL Profile',`
 <p class="muted">UDIL URL + authentication code + username/password. Secrets encrypted save honge, screen par wapas nahi dikhenge.</p>
 <div class="form-grid"><label>Profile Name<input id="name" value="${esc(r.name||'Local UDIL 3.3.1')}"></label>
 <label>UDIL URL<input id="base_url" value="${esc(r.base_url||'')}" placeholder="Enter UDIL service URL"></label>
 <label>Username<input id="username" value="${esc(r.username||'udil')}"></label>
 <label>Password<input id="password" type="password" placeholder="${r.id?'Leave blank to keep':'UDIL password'}"></label>
 <label>Authentication Code<input id="auth_code" type="password" placeholder="${r.id?'Leave blank to keep':'Authentication code'}"></label>
 <label>Default Profile<input id="is_default" type="checkbox" ${r.is_default?'checked':''}></label></div>
 <button class="primary big" onclick="saveProfile(${r.id||'null'})">Save UDIL Profile</button>`)}
async function saveProfile(id){const b=formVals(['name','base_url','username','password','auth_code','is_default']);if(id)b.id=id;await submit('/api/udil-profiles',b,'UDIL profile saved (secrets encrypted)')}
function meterForm(){modal('Create Meter via UDIL',`<div class="form-grid">
 <label>MSN<input id="msn" placeholder="3612345678"></label><label>Customer Reference<input id="customer_reference"></label>
 <input type="hidden" id="manufacturer" value="MicroTech">
 <label>DDS Type<select id="dds_type"><option>DDS-60</option><option>DDS-50</option><option>DDS-65</option><option>DDS-98</option><option>APMS</option></select></label>
 <label>Model<input id="model" value="AMI"></label><label>Phase<select id="phase"><option>3</option><option>1</option></select></label>
 <label>SIM Number<input id="sim_number" value="03001112223"></label><label>Bidirectional / Net<input id="bidirectional" type="checkbox"></label></div>
 <button class="primary big" onclick="submit('/api/meters',formVals(['msn','customer_reference','manufacturer','dds_type','model','phase','sim_number','bidirectional']),'Meter creation sent via UDIL')">Create Meter via UDIL</button>`)}
function bulkMeterForm(){modal('Bulk Meter Creation CSV',`<p class="muted">One meter per line: MSN, Customer Reference, Manufacturer, DDS Type, SIM Number</p><label>CSV<textarea id="csv" rows="9">MSN,Customer Reference,Manufacturer,DDS Type,SIM Number
3611111111,REF-101,MicroTech,DDS-60,03001111111
3612222222,REF-102,MicroTech,DDS-60,03002222222</textarea></label><button class="primary big" onclick="submit('/api/meters/bulk',{csv:document.getElementById('csv').value},'Bulk meter creation processed')">Create Bulk via UDIL</button>`)}
async function operationScreen(m){
 const services=m==='operations'?[['aux_relay_operations','DCO / RCO'],['on_demand_data_read','On-Demand Data Read'],['on_demand_parameter_read','On-Demand Parameter Read'],['update_meter_status','Meter Activate/Deactivate']]
 :m==='load_management'?[['sanctioned_load_control','Sanctioned Load Import/Export'],['load_shedding_scheduling','Load Shedding Schedule']]
 :[['time_synchronization','Time Synchronization'],['meter_data_sampling','Sampling / Interval'],['activate_meter_optical_port','Optical Port'],['update_mdi_reset_date','MDI Reset Date'],['update_ip_port','IP / Port'],['update_wake_up_sim_number','Wakeup SIM'],['update_time_of_use','TOU Calendar'],['update_major_alarms','Major Alarms'],['apms_tripping_events','APMS Tripping']];
 const meters=await api('/api/data/meters?limit=100');
 content.innerHTML=`<div class="card"><h3>${TITLES[m]}</h3><p class="muted">The command is sent through the UDIL profile and stays pending until the meter connects to the MDC and confirms execution.</p>
 <div class="form-grid"><label>Meter MSN<select id="opMsn">${meters.rows.map(x=>`<option>${esc(x.msn)}</option>`).join('')}</select></label>
 <label>Service<select id="opService">${services.map(s=>`<option value="${s[0]}">${s[1]}</option>`).join('')}</select></label>
 <label>Relay (DCO=0 / RCO=1)<select id="relay_operate"><option value="0">0 - Disconnect</option><option value="1">1 - Reconnect</option></select></label>
 <label>Load Limit Import kW<input id="load_limit" type="number" value="5"></label>
 <label>Load Limit Export kW<input id="load_limit_export" type="number" value="3"></label>
 <label>Sampling Interval Minutes<input id="sampling_interval" type="number" value="15"></label>
 <label>Read Type<select id="type"><option>INST</option><option>BILL</option><option>MBIL</option><option>LPRO</option><option>EVNT</option><option>AUXR</option><option>SANC</option></select></label>
 <label>Reason<input id="reason" placeholder="Reason / office order"></label></div>
 <button class="primary big" onclick="sendOperation()">Send via UDIL</button><div id="opResult"></div></div>
 <div class="card"><h3>Operation History</h3><div id="opHistory"></div></div>`;
 const ops=await api('/api/data/operations?limit=50');opHistory.innerHTML=table(ops.rows,['id','msn','service','status','status_level','transaction_id','created_at'])+ops.rows.map(r=>`<button onclick="refreshOp(${r.id})">Refresh #${r.id}</button>`).join(' ');
}
async function sendOperation(){if(Date.now()>=pinOkUntil)return pinGate(sendOperation);const b={msn:opMsn.value,service:opService.value,relay_operate:relay_operate.value,load_limit:load_limit.value,load_limit_export:load_limit_export.value,sampling_interval:sampling_interval.value,type:type.value,reason:reason.value};
 try{const r=await api('/api/operations',{method:'POST',body:JSON.stringify(b)});opResult.innerHTML=`<p><b>Status:</b> ${pill(r.status)} <b>Transaction:</b> ${esc(r.transaction_id)}</p><pre>${esc(JSON.stringify(r.response,null,2))}</pre>`;toast('Command sent via UDIL')}catch(e){toast('Error: '+e.message)}}
async function graphs(){const d=await api('/api/graphs');const max=Math.max(...d.daily_load.map(x=>+x.peak_kw||0),1);
 content.innerHTML=`<div class="card"><h3>Daily Load / Peak</h3>${d.daily_load.map(x=>`<div class="bar-row"><span>${esc(x.day)}</span><div class="bar"><i style="width:${+x.peak_kw/max*100}%"></i></div><b>${esc(x.peak_kw)} kW</b></div>`).join('')}</div>
 <div class="grid"><div class="card"><h3>Feeder Load</h3>${table(d.feeder_load)}</div><div class="card"><h3>PMT Loading</h3>${table(d.pmt_loading)}</div><div class="card"><h3>Alarm Categories</h3>${table(d.alarm_categories)}</div></div>`}
async function reports(){const d=await api('/api/reports/summary');
 content.innerHTML=`<div class="tabs"><button class="active">Billing</button><button onclick="toast('Date-wise export neeche readings se karein')">Communication</button></div>
 <div class="grid"><div class="card"><h3>Billing Summary</h3>${table(d.billing)}</div><div class="card"><h3>Communication</h3>${table(d.communication)}<h3>Operations</h3>${table(d.operations)}</div></div>
 <h3>Readings — Search, Date-wise Filter, Export</h3>`+toolbar('readings');await loadDataset('readings')}
async function usersScreen(){
 content.innerHTML=`<div class="tabs"><button class="active" onclick="usersTab()">Users</button><button onclick="permsTab()">Role Permissions Matrix</button></div><div id="userOut"></div>`;await usersTab()}
async function usersTab(){userOut.innerHTML=toolbar('users',perm('users','write')?`<button class="primary" onclick="userForm()">+ User</button>`:'');await loadDataset('users')}
function userForm(){modal('Add User',`<div class="form-grid"><label>Username<input id="username"></label><label>Full Name<input id="full_name"></label><label>Password<input id="password" type="password"></label><label>Role<select id="role"><option>VIEWER</option><option>OPERATOR</option><option>SUPER_ADMIN</option></select></label></div><button class="primary big" onclick="submit('/api/users',formVals(['username','full_name','password','role']))">Save User</button>`)}
async function permsTab(){const d=await api('/api/roles/permissions');cache.perms=d;
 userOut.innerHTML=`<div class="card"><label>Role<select id="permRole" onchange="renderPerms()">${Object.keys(d).map(r=>`<option>${r}</option>`).join('')}</select></label><div id="permOut"></div>
 <button class="primary" onclick="savePerms()">Save Permissions</button><p class="muted">Menus follow these permissions, and access is also enforced by the server.</p></div>`;renderPerms()}
function renderPerms(){const role=permRole.value,p=cache.perms[role];const acts=['read','write','update','delete','search','export'];
 permOut.innerHTML=`<div class="tablewrap"><table><thead><tr><th>Module</th>${acts.map(a=>`<th>${a}</th>`).join('')}</tr></thead><tbody>
 ${Object.keys(p).map(m=>`<tr><td><b>${m}</b></td>${acts.map(a=>`<td><input type="checkbox" data-m="${m}" data-a="${a}" ${p[m][a]?'checked':''}></td>`).join('')}</tr>`).join('')}</tbody></table></div>`}
async function savePerms(){if(Date.now()>=pinOkUntil)return pinGate(savePerms);const permissions={};document.querySelectorAll('#permOut input').forEach(i=>{permissions[i.dataset.m]=permissions[i.dataset.m]||{};permissions[i.dataset.m][i.dataset.a]=i.checked});
 await api('/api/roles/permissions',{method:'POST',body:JSON.stringify({role:permRole.value,permissions})});toast('Permissions saved; menu next login/refresh par update hoga');ME=await api('/api/me');buildNav()}

async function groupsScreen(){
 const d=await api('/api/groups');cache.groups=d;
 content.innerHTML=`<div class="card"><h3>Hierarchy Groups</h3>
 <p class="muted"><b>C Group</b> hierarchy visibility • <b>M Group</b> meters • <b>R Group</b> action rights • <b>N Group</b> navigation menus (hide/show, PDF/Excel) • <b>Login Group</b> combines all four groups for assignment to a user.</p>
 <div class="tabs">
 <button class="active" onclick="groupTab('C',this)">C Group</button><button onclick="groupTab('M',this)">M Group</button>
 <button onclick="groupTab('R',this)">R Group</button><button onclick="groupTab('N',this)">N Group</button>
 <button onclick="groupTab('LOGIN',this)">Login Groups / Assign</button></div>
 <div id="groupOut"></div></div>`;
 groupTab('C',document.querySelector('.tabs button'));
}
function groupTab(t,btn){
 document.querySelectorAll('.tabs button').forEach(b=>b.classList.remove('active'));if(btn)btn.classList.add('active');
 const d=cache.groups;
 if(t==='C'){groupOut.innerHTML=`<h4>C Group — hierarchy visibility</h4>${table(d.c_groups,['id','name','description','details'])}
  <div class="form-grid"><label>Group Name<input id="gName"></label><label>Description<input id="gDesc"></label></div>
  <p class="muted">Hierarchy nodes tick karein (node + us ke neeche sab visible):</p>
  ${d.hierarchy.map(h=>`<label style="display:inline-block;margin:3px 10px"><input type="checkbox" class="cNode" value="${h.id}"> ${esc(h.level)} ${esc(h.code)} ${esc(h.name)}</label>`).join('')}
  <br><button class="primary" onclick="saveGroup('C')">Save C_GROUP</button>`}
 if(t==='M'){groupOut.innerHTML=`<h4>M Group — meters visibility/operable</h4>${table(d.m_groups,['id','name','description','details'])}
  <div class="form-grid"><label>Group Name<input id="gName"></label><label>Description<input id="gDesc"></label></div>
  ${d.meters.map(m=>`<label style="display:inline-block;margin:3px 10px"><input type="checkbox" class="mMeter" value="${m.id}"> ${esc(m.msn)} ${esc(m.manufacturer)} ${esc(m.dds_type)}</label>`).join('')}
  <br><button class="primary" onclick="saveGroup('M')">Save M_GROUP</button>`}
 if(t==='R'){groupOut.innerHTML=`<h4>R Group — action rights</h4>${table(d.r_groups,['id','name','description','details'])}
  <div class="form-grid"><label>Group Name<input id="gName"></label><label>Description<input id="gDesc"></label></div>
  <div class="tablewrap"><table><thead><tr><th>Module</th>${['read','write','update','delete','search','export'].map(a=>`<th>${a}</th>`).join('')}</tr></thead><tbody>
  ${d.modules.map(m=>`<tr><td><b>${m}</b></td>${['read','write','update','delete','search','export'].map(a=>`<td><input type="checkbox" class="rPerm" data-m="${m}" data-a="${a}" ${a==='read'||a==='search'?'checked':''}></td>`).join('')}</tr>`).join('')}
  </tbody></table></div><button class="primary" onclick="saveGroup('R')">Save R_GROUP</button>`}
 if(t==='N'){groupOut.innerHTML=`<h4>N Group — navigation menus hide/show</h4>${table(d.n_groups,['id','name','description','details'])}
  <div class="form-grid"><label>Group Name<input id="gName"></label><label>Description<input id="gDesc"></label></div>
  ${d.modules.map(m=>`<label style="display:inline-block;margin:3px 10px"><input type="checkbox" class="nMod" value="${m}" checked> ${m}</label>`).join('')}
  <br><button class="primary" onclick="saveGroup('N')">Save N_GROUP</button>`}
 if(t==='LOGIN'){groupOut.innerHTML=`<h4>Login Groups — C+M+R+N bundle</h4>${table(d.login_groups,['id','name','c_group_name','m_group_name','r_group_name','n_group_name'])}
  <div class="form-grid"><label>Login Group Name<input id="gName"></label>
  <label>C Group<select id="lgC">${d.c_groups.map(g=>`<option value="${g.id}">${esc(g.name)}</option>`).join('')}</select></label>
  <label>M Group<select id="lgM">${d.m_groups.map(g=>`<option value="${g.id}">${esc(g.name)}</option>`).join('')}</select></label>
  <label>R Group<select id="lgR">${d.r_groups.map(g=>`<option value="${g.id}">${esc(g.name)}</option>`).join('')}</select></label>
  <label>N Group<select id="lgN">${d.n_groups.map(g=>`<option value="${g.id}">${esc(g.name)}</option>`).join('')}</select></label></div>
  <button class="primary" onclick="saveGroup('LOGIN')">Save Login Group</button>
  <h4>User Assignment</h4>${table(d.users,['id','login_code','username','full_name','role','login_group'])}
  <div class="form-grid"><label>User<select id="assignUser">${d.users.map(u=>`<option value="${u.id}">${esc(u.login_code||'')} ${esc(u.username)}</option>`).join('')}</select></label>
  <label>Login Group<select id="assignGroup">${d.login_groups.map(g=>`<option value="${g.id}">${esc(g.name)}</option>`).join('')}</select></label></div>
  <button class="primary" onclick="assignLoginGroup()">Assign to User</button>`}
}
async function saveGroup(t){
 let b={type:t,name:gName.value,description:document.getElementById('gDesc')?.value||''};
 if(t==='C')b.node_ids=[...document.querySelectorAll('.cNode:checked')].map(x=>+x.value);
 if(t==='M')b.meter_ids=[...document.querySelectorAll('.mMeter:checked')].map(x=>+x.value);
 if(t==='N')b.modules=[...document.querySelectorAll('.nMod:checked')].map(x=>x.value);
 if(t==='R'){b.permissions={};document.querySelectorAll('.rPerm').forEach(i=>{b.permissions[i.dataset.m]=b.permissions[i.dataset.m]||{};b.permissions[i.dataset.m][i.dataset.a]=i.checked})}
 if(t==='LOGIN'){b.cs_group_id=+lgC.value;b.meter_group_id=+lgM.value;b.rights_group_id=+lgR.value;b.nav_group_id=+lgN.value}
 await submit('/api/groups',b,t+' group saved');
}
async function assignLoginGroup(){
 if(Date.now()>=pinOkUntil)return pinGate(assignLoginGroup);
 await api('/api/groups/assign',{method:'POST',body:JSON.stringify({user_id:+assignUser.value,login_group_id:+assignGroup.value})});
 toast('Login group assigned');refresh();
}

async function globalSearch(){const q=globalQ.value;if(!q)return;const d=await api('/api/search?q='+encodeURIComponent(q));
 content.innerHTML=`<div class="card"><h3>Search: ${esc(q)}</h3><h4>Meters</h4>${table(d.meters,['msn','customer_name','manufacturer','dds_type','live_status'])}<h4>Customers</h4>${table(d.customers,['reference_no','name','phone','status'])}<h4>Hierarchy</h4>${table(d.hierarchy,['level','code','name'])}</div>`}
(async()=>{try{ME=await api('/api/me');showApp()}catch{}})();
