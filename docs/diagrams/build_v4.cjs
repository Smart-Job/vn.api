// Repairs the native Visual Paradigm v3 project without changing the original.
// Run with Node 22+: node docs/diagrams/build_v4.cjs
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { DatabaseSync } = require('node:sqlite');

const source = 'C:/Users/ADMIN/Desktop/SmartJob-UseCase-v3.vpp';
const destination = path.join(__dirname, 'SmartJob-UseCase-v4.vpp');
fs.copyFileSync(source, destination);
const db = new DatabaseSync(destination);
const usedIds = new Set();
for (const table of ['MODEL_ELEMENT', 'DIAGRAM_ELEMENT', 'DIAGRAM']) {
  for (const row of db.prepare(`SELECT ID FROM ${table}`).all()) usedIds.add(row.ID);
}
const id = () => {
  let value;
  do {
    value = Array.from(crypto.randomBytes(16), x => 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'[x % 62]).join('');
  } while (usedIds.has(value));
  usedIds.add(value);
  return value;
};
const str = blob => Buffer.from(blob).toString('utf8');
const blob = value => Buffer.from(value, 'utf8');
const replace = (s, old, next) => s.split(old).join(next);
const diagram = prefix => {
  const row = db.prepare('SELECT * FROM DIAGRAM WHERE NAME LIKE ?').get(prefix + '%');
  if (!row) throw new Error('Missing diagram: ' + prefix);
  return row;
};
const elements = (g, type, name) => db.prepare(`
  SELECT e.*, m.NAME MODEL_NAME, m.DEFINITION MODEL_DEFINITION,
         m.PARENT_ID MODEL_PARENT_ID, m.USER_ID MODEL_USER_ID
  FROM DIAGRAM_ELEMENT e JOIN MODEL_ELEMENT m ON m.ID=e.MODEL_ELEMENT_ID
  WHERE e.DIAGRAM_ID=? AND e.SHAPE_TYPE=? AND m.NAME=?`).all(g.ID, type, name);
const element = (g, type, name) => {
  const rows = elements(g, type, name);
  if (rows.length !== 1) throw new Error(`Expected one ${type} ${name} in ${g.NAME}: ${rows.length}`);
  return rows[0];
};
const getModel = mid => db.prepare('SELECT * FROM MODEL_ELEMENT WHERE ID=?').get(mid);
const setModelText = (mid, text) => db.prepare('UPDATE MODEL_ELEMENT SET DEFINITION=? WHERE ID=?').run(blob(text), mid);
const getShape = sid => db.prepare('SELECT * FROM DIAGRAM_ELEMENT WHERE ID=?').get(sid);
const setShapeText = (sid, text) => db.prepare('UPDATE DIAGRAM_ELEMENT SET DEFINITION=? WHERE ID=?').run(blob(text), sid);
const setDiagramText = (gid, text) => db.prepare('UPDATE DIAGRAM SET DEFINITION=? WHERE ID=?').run(blob(text), gid);
function editList(text, property, transform, quoted=false) {
  const marker = '\t' + property + '=('
  const start = text.indexOf(marker);
  let values;
  let end;
  if (start >= 0) {
    end = text.indexOf('\n\t);', start) + 4;
    if (end < 4) throw new Error('Unclosed list ' + property);
    const body = text.slice(start + marker.length, end - 4);
    values = [...body.matchAll(quoted ? /"[^"]+"/g : /<[^>]+>/g)].map(x => x[0]);
  } else {
    const nil = '\t' + property + '=NULL;';
    const nilAt = text.indexOf(nil);
    if (nilAt < 0) return text;
    values = [];
    end = nilAt + nil.length;
  }
  const output = transform(values);
  const prefix = output.length ? `${marker}\n\t\t${output.join(', \n\t\t')}\n\t);` : `\t${property}=NULL;`;
  return text.slice(0, start >= 0 ? start : end - (`\t${property}=NULL;`).length) + prefix + text.slice(end);
}
function removeRef(text, property, key, quoted=false) {
  return editList(text, property, entries => entries.filter(x => !x.includes(key)), quoted);
}
function addRef(text, property, value, quoted=false) {
  return editList(text, property, entries => entries.includes(value) ? entries : [...entries, value], quoted);
}
function parentChildRef(parentId, oldId, newId) {
  const row = getModel(parentId);
  if (!row) throw new Error('Missing parent model ' + parentId);
  const text = str(row.DEFINITION);
  const match = [...text.matchAll(/<[^>]+>/g)].map(x => x[0]).find(x => x.endsWith(':' + oldId + '>'));
  if (!match) throw new Error('Missing child ref for ' + oldId);
  setModelText(parentId, addRef(text, 'Child', replace(match, oldId, newId)));
}
function pruneModelReferences(key) {
  for (const row of db.prepare('SELECT ID, DEFINITION FROM MODEL_ELEMENT').all()) {
    let text = str(row.DEFINITION);
    if (!text.includes(key)) continue;
    const old = text;
    for (const prop of ['Child', 'FromSimpleRelationships', 'ToSimpleRelationships',
                        'FromEndRelationships', 'ToEndRelationships']) text = removeRef(text, prop, key);
    if (text !== old) setModelText(row.ID, text);
  }
}
function removeElement(row) {
  const gid = row.DIAGRAM_ID, sid = row.ID, mid = row.MODEL_ELEMENT_ID;
  const g = db.prepare('SELECT * FROM DIAGRAM WHERE ID=?').get(gid);
  let dt = str(g.DEFINITION);
  dt = removeRef(dt, 'Child', sid);
  dt = removeRef(dt, 'customizedSortDiagramElementIds', sid, true);
  setDiagramText(gid, dt);
  if (row.PARENT_ID) {
    const parent = getShape(row.PARENT_ID);
    let text = str(parent.DEFINITION);
    text = removeRef(text, 'ContainedDiagramElements', sid);
    text = removeRef(text, 'customizedSortDiagramElementIds', sid, true);
    setShapeText(parent.ID, text);
  } else {
    const system = db.prepare("SELECT * FROM DIAGRAM_ELEMENT WHERE DIAGRAM_ID=? AND SHAPE_TYPE='System'").get(gid);
    if (system) setShapeText(system.ID, removeRef(str(system.DEFINITION), 'customizedSortDiagramElementIds', sid, true));
  }
  db.prepare('DELETE FROM DIAGRAM_ELEMENT WHERE ID=?').run(sid);
  if (!db.prepare('SELECT 1 FROM DIAGRAM_ELEMENT WHERE MODEL_ELEMENT_ID=? LIMIT 1').get(mid)) {
    pruneModelReferences(mid);
    db.prepare('DELETE FROM MODEL_ELEMENT WHERE ID=?').run(mid);
  }
}
function removeLinks(g, type, predicate) {
  const rows = db.prepare(`SELECT e.*, m.DEFINITION MODEL_DEFINITION FROM DIAGRAM_ELEMENT e
    JOIN MODEL_ELEMENT m ON m.ID=e.MODEL_ELEMENT_ID WHERE e.DIAGRAM_ID=? AND e.SHAPE_TYPE=?`).all(g.ID, type);
  for (const row of rows) if (predicate(row)) {
    pruneModelReferences(row.MODEL_ELEMENT_ID);
    removeElement(row);
  }
}
const endpoint = (definition, key) => definition.match(new RegExp('\\b' + key + '=<([^>]+)>'))?.[1].split(':').at(-1);
const assocEnds = definition => [...definition.matchAll(/\btype=<([^>]+)>/g)].map(x => x[1].split(':').at(-1));
const modelName = mid => getModel(mid)?.NAME;
function relationEnds(row) {
  const text = str(row.MODEL_DEFINITION);
  return row.SHAPE_TYPE === 'Association' ? assocEnds(text) : [endpoint(text, 'fromModel'), endpoint(text, 'toModel')];
}
function removeRelations(g, types, test) {
  for (const type of types) removeLinks(g, type, row => {
    const [a,b] = relationEnds(row);
    return test(type, modelName(a), modelName(b), row);
  });
}
function removeNamed(g, type, name) {
  removeElement(element(g, type, name));
}
function replaceTop(text, key, value) {
  const re = new RegExp('(\\n\\t' + key + '=)-?\\d+(;)');
  if (!re.test(text)) throw new Error('Missing top-level ' + key);
  return text.replace(re, '$1' + value + '$2');
}
function setPos(row, x, y) {
  let text = str(getShape(row.ID).DEFINITION);
  text = replaceTop(replaceTop(text, 'x', x), 'y', y);
  setShapeText(row.ID, text);
}
function appendShapeRefs(g, parentShape, sid) {
  let dt = str(db.prepare('SELECT DEFINITION FROM DIAGRAM WHERE ID=?').get(g.ID).DEFINITION);
  dt = addRef(dt, 'Child', `<${g.ID}:${sid}>`);
  dt = addRef(dt, 'customizedSortDiagramElementIds', `"${sid}"`, true);
  setDiagramText(g.ID, dt);
  if (parentShape) {
    let st = str(getShape(parentShape).DEFINITION);
    st = addRef(st, 'ContainedDiagramElements', `<${g.ID}:${sid}>`);
    st = addRef(st, 'customizedSortDiagramElementIds', `"${sid}"`, true);
    setShapeText(parentShape, st);
  }
}
function ownIds(modelText) {
  return {
    view: modelText.match(/\{([A-Za-z0-9]{16}):"View":ModelView/)?.[1],
    fromEnd: modelText.match(/\bfrom=\{([A-Za-z0-9]{16}):NULL:AssociationEnd/)?.[1],
    toEnd: modelText.match(/\bto=\{([A-Za-z0-9]{16}):NULL:AssociationEnd/)?.[1],
  };
}
function cloneShape(g, original, nextName, x, y, userId) {
  const mid=id(),sid=id();
  const oldModel=getModel(original.MODEL_ELEMENT_ID);
  let mt=str(oldModel.DEFINITION), st=str(original.DEFINITION);
  const own=ownIds(mt), nv=id();
  mt=replace(replace(replace(mt,original.MODEL_ELEMENT_ID,mid),original.ID,sid),own.view,nv);
  st=replace(replace(st,original.MODEL_ELEMENT_ID,mid),original.ID,sid);
  mt=replace(mt,oldModel.NAME,nextName);
  st=replace(st,oldModel.NAME,nextName);
  if (oldModel.USER_ID) mt=replace(mt,oldModel.USER_ID,userId);
  for(const prop of ['FromEndRelationships','ToEndRelationships',
                     'FromSimpleRelationships','ToSimpleRelationships']) {
    mt=editList(mt,prop,()=>[]);
  }
  st=replaceTop(replaceTop(st,'x',x),'y',y);
  db.prepare(`INSERT INTO MODEL_ELEMENT(ID,USER_ID,USER_ID_PARENT,MODEL_TYPE,PARENT_ID,NAME,
    DEFINITION,MIRROR_SOURCE,AUTHOR,CREATE_AT,LAST_MOD_AT) VALUES(?,?,?,?,?,?,?,?,?,?,?)`).run(
      mid,userId,oldModel.USER_ID_PARENT,oldModel.MODEL_TYPE,oldModel.PARENT_ID,nextName,
      blob(mt),oldModel.MIRROR_SOURCE,oldModel.AUTHOR,oldModel.CREATE_AT,oldModel.LAST_MOD_AT);
  db.prepare(`INSERT INTO DIAGRAM_ELEMENT(ID,SHAPE_TYPE,DIAGRAM_ID,MODEL_ELEMENT_ID,
    COMPOSITE_MODEL_ELEMENT_ADDRESS,REF_MODEL_ELEMENT_ADDRESS,PARENT_ID,DEFINITION)
    VALUES(?,?,?,?,?,?,?,?)`).run(sid,original.SHAPE_TYPE,g.ID,mid,
      original.COMPOSITE_MODEL_ELEMENT_ADDRESS,original.REF_MODEL_ELEMENT_ADDRESS,original.PARENT_ID,blob(st));
  parentChildRef(oldModel.PARENT_ID,original.MODEL_ELEMENT_ID,mid);
  appendShapeRefs(g,original.PARENT_ID,sid);
  return {ID:sid, MODEL_ELEMENT_ID:mid, DIAGRAM_ID:g.ID, PARENT_ID:original.PARENT_ID, SHAPE_TYPE:original.SHAPE_TYPE};
}
function addRelationRef(mid, prop, value) {
  setModelText(mid,addRef(str(getModel(mid).DEFINITION),prop,value));
}
function cloneAssociation(g, template, fromShape, toShape) {
  const original=getModel(template.MODEL_ELEMENT_ID), oldT=str(original.DEFINITION);
  const oldS=str(template.DEFINITION), own=ownIds(oldT);
  const rel=id(), shape=id(), view=id(), fromEnd=id(), toEnd=id();
  const oldFrom=assocEnds(oldT)[0],oldTo=assocEnds(oldT)[1];
  const newFrom=fromShape.MODEL_ELEMENT_ID,newTo=toShape.MODEL_ELEMENT_ID;
  const oldFromShape=oldS.match(/\b_fromShape=<[^:>]+:([^>]+)>/)?.[1];
  const oldToShape=oldS.match(/\b_toShape=<[^:>]+:([^>]+)>/)?.[1];
  let mt=oldT,st=oldS;
  for(const [a,b] of [[original.ID,rel],[template.ID,shape],[own.view,view],
                      [own.fromEnd,fromEnd],[own.toEnd,toEnd],[oldFrom,newFrom],[oldTo,newTo]]) {
    if(a&&b) mt=replace(mt,a,b);
  }
  for(const [a,b] of [[original.ID,rel],[template.ID,shape],
                      [oldFromShape,fromShape.ID],[oldToShape,toShape.ID]]) {
    if(a&&b) st=replace(st,a,b);
  }
  db.prepare(`INSERT INTO MODEL_ELEMENT(ID,USER_ID,USER_ID_PARENT,MODEL_TYPE,PARENT_ID,NAME,
    DEFINITION,MIRROR_SOURCE,AUTHOR,CREATE_AT,LAST_MOD_AT) VALUES(?,?,?,?,?,?,?,?,?,?,?)`).run(
      rel,null,null,'Association',original.PARENT_ID,null,blob(mt),null,original.AUTHOR,
      original.CREATE_AT,original.LAST_MOD_AT);
  db.prepare(`INSERT INTO DIAGRAM_ELEMENT(ID,SHAPE_TYPE,DIAGRAM_ID,MODEL_ELEMENT_ID,
    COMPOSITE_MODEL_ELEMENT_ADDRESS,REF_MODEL_ELEMENT_ADDRESS,PARENT_ID,DEFINITION)
    VALUES(?,?,?,?,?,?,?,?)`).run(shape,'Association',g.ID,rel,
      template.COMPOSITE_MODEL_ELEMENT_ADDRESS,template.REF_MODEL_ELEMENT_ADDRESS,null,blob(st));
  parentChildRef(original.PARENT_ID,original.ID,rel);
  appendShapeRefs(g,null,shape);
  const oldRefFrom=[...str(getModel(oldFrom).DEFINITION).matchAll(/<[^>]+>/g)].map(x=>x[0]).find(x=>x.includes(original.ID+'$'+own.fromEnd));
  const oldRefTo=[...str(getModel(oldTo).DEFINITION).matchAll(/<[^>]+>/g)].map(x=>x[0]).find(x=>x.includes(original.ID+'$'+own.toEnd));
  if(!oldRefFrom||!oldRefTo)throw new Error('Missing association endpoint refs');
  const newRefFrom=replace(replace(oldRefFrom,original.ID,rel),own.fromEnd,fromEnd);
  const newRefTo=replace(replace(oldRefTo,original.ID,rel),own.toEnd,toEnd);
  addRelationRef(newFrom,'FromEndRelationships',newRefFrom);
  addRelationRef(newTo,'ToEndRelationships',newRefTo);
  return {ID:shape,MODEL_ELEMENT_ID:rel};
}
function reverseExtend(row) {
  const mt=str(getModel(row.MODEL_ELEMENT_ID).DEFINITION),st=str(getShape(row.ID).DEFINITION);
  const a=mt.match(/\bfromModel=<([^>]+)>/)?.[1],b=mt.match(/\btoModel=<([^>]+)>/)?.[1];
  const sa=st.match(/\b_fromShape=<([^>]+)>/)?.[1],sb=st.match(/\b_toShape=<([^>]+)>/)?.[1];
  if(!a||!b||!sa||!sb)throw new Error('Invalid extend model');
  let next=mt.replace('fromModel=<'+a+'>','fromModel=__TEMP__').replace('toModel=<'+b+'>','toModel=<'+a+'>').replace('fromModel=__TEMP__','fromModel=<'+b+'>');
  setModelText(row.MODEL_ELEMENT_ID,next);
  next=st.replace('_fromShape=<'+sa+'>','_fromShape=__TEMP__').replace('_toShape=<'+sb+'>','_toShape=<'+sa+'>').replace('_fromShape=__TEMP__','_fromShape=<'+sb+'>');
  const points=next.match(/\b_points="([^"]+)"/)?.[1];
  if(points){const parts=points.split(';').filter(Boolean);if(parts.length===2)next=next.replace('_points="'+points+'"','_points="'+parts.reverse().join(';')+';"');}
  setShapeText(row.ID,next);
  const fromId=a.split(':').at(-1),toId=b.split(':').at(-1),rel=row.MODEL_ELEMENT_ID;
  let fromText=str(getModel(fromId).DEFINITION),toText=str(getModel(toId).DEFINITION);
  const ref=[...fromText.matchAll(/<[^>]+>/g)].map(x=>x[0]).find(x=>x.endsWith(':'+rel+'>'));
  if(!ref)throw new Error('Missing extend source ref');
  fromText=removeRef(fromText,'FromSimpleRelationships',rel);
  toText=removeRef(toText,'ToSimpleRelationships',rel);
  fromText=addRef(fromText,'ToSimpleRelationships',ref);
  toText=addRef(toText,'FromSimpleRelationships',ref);
  setModelText(fromId,fromText);setModelText(toId,toText);
}
function changeAssocTarget(row, nextShape) {
  const model=getModel(row.MODEL_ELEMENT_ID),mt=str(model.DEFINITION);
  const oldTarget=assocEnds(mt)[1];
  const oldShapeId=str(row.DEFINITION).match(/\b_toShape=<[^:>]+:([^>]+)>/)?.[1];
  const toEnd=ownIds(mt).toEnd;
  let next=replace(mt,oldTarget,nextShape.MODEL_ELEMENT_ID);
  setModelText(model.ID,next);
  next=replace(str(row.DEFINITION),oldShapeId,nextShape.ID);
  setShapeText(row.ID,next);
  const oldModel=getModel(oldTarget),rel=model.ID;
  const ref=[...str(oldModel.DEFINITION).matchAll(/<[^>]+>/g)].map(x=>x[0]).find(x=>x.includes(rel+'$'+toEnd));
  if(!ref)throw new Error('Missing old target relationship ref');
  setModelText(oldTarget,removeRef(str(oldModel.DEFINITION),'ToEndRelationships',rel));
  addRelationRef(nextShape.MODEL_ELEMENT_ID,'ToEndRelationships',ref);
}
function shapeGeometry(g) {
  const system=db.prepare("SELECT * FROM DIAGRAM_ELEMENT WHERE DIAGRAM_ID=? AND SHAPE_TYPE='System'").get(g.ID);
  const sys=str(system.DEFINITION);
  const field=(text,key)=>Number(text.match(new RegExp('\\n\\t'+key+'=(-?\\d+);'))?.[1]);
  const sx=field(sys,'x'),sy=field(sys,'y');
  const result=new Map();
  for(const row of db.prepare('SELECT * FROM DIAGRAM_ELEMENT WHERE DIAGRAM_ID=?').all(g.ID)){
    if(!['UseCase','Actor'].includes(row.SHAPE_TYPE))continue;
    const text=str(row.DEFINITION),inside=!!row.PARENT_ID;
    result.set(row.ID,{x:field(text,'x')+(inside?sx:0),y:field(text,'y')+(inside?sy:0),
      w:field(text,'width'),h:field(text,'height'),type:row.SHAPE_TYPE});
  }
  return result;
}
function routeRelations(g) {
  const shapes=shapeGeometry(g);
  for(const row of db.prepare(`SELECT * FROM DIAGRAM_ELEMENT WHERE DIAGRAM_ID=?
    AND SHAPE_TYPE IN ('Association','Include','Extend')`).all(g.ID)){
    let text=str(row.DEFINITION);
    const fromId=text.match(/\b_fromShape=<[^:>]+:([^>]+)>/)?.[1];
    const toId=text.match(/\b_toShape=<[^:>]+:([^>]+)>/)?.[1];
    const a=shapes.get(fromId),b=shapes.get(toId);
    if(!a||!b)throw new Error('Dangling connector '+row.ID);
    let ap,bp;
    const acx=a.x+a.w/2,acy=a.y+a.h/2,bcx=b.x+b.w/2,bcy=b.y+b.h/2;
    if(Math.abs(acx-bcx)>Math.abs(acy-bcy)*0.7){
      ap=bcx>acx?[a.w,a.h/2]:[0,a.h/2];
      bp=bcx>acx?[0,b.h/2]:[b.w,b.h/2];
    }else{
      ap=bcy>acy?[a.w/2,a.h]:[a.w/2,0];
      bp=bcy>acy?[b.w/2,0]:[b.w/2,b.h];
    }
    const ax=a.x+ap[0],ay=a.y+ap[1],bx=b.x+bp[0],by=b.y+bp[1];
    text=text.replace(/\b_points="[^"]*"/,`_points="${ap.join(',')};${bp.join(',')};"`);
    for(const [key,value] of [['x',Math.min(ax,bx)-a.x-10],['y',Math.min(ay,by)-a.y-10],
       ['width',Math.abs(ax-bx)+20],['height',Math.abs(ay-by)+20]])text=replaceTop(text,key,Math.round(value));
    setShapeText(row.ID,text);
  }
}

db.exec('BEGIN IMMEDIATE');
try {
  // Rename project metadata.
  const info=db.prepare('SELECT ID,DEFINITION FROM PROJECT_INFO').get();
  db.prepare('UPDATE PROJECT_INFO SET NAME=?,DEFINITION=? WHERE ID=?').run('SmartJob-UseCase-v4',
    blob(replace(str(info.DEFINITION),'SmartJob-UseCase-v3','SmartJob-UseCase-v4')),info.ID);

  // A login is an authentication prerequisite, not included in each protected goal.
  for(const g of db.prepare('SELECT * FROM DIAGRAM').all()){
    if(g.NAME.startsWith('UC00'))continue;
    removeRelations(g,['Include'],(_,a,b)=>b==='Đăng nhập');
    if(!g.NAME.startsWith('UC03') && elements(g,'UseCase','Đăng nhập').length)removeNamed(g,'UseCase','Đăng nhập');
  }
  const auth=diagram('UC03');
  removeRelations(auth,['Include'],(_,a,b)=>b==='Kiểm tra thông tin đăng nhập');
  removeNamed(auth,'UseCase','Kiểm tra thông tin đăng nhập');
  const shared=element(auth,'UseCase','Đăng nhập Người tìm việc');
  db.prepare('UPDATE MODEL_ELEMENT SET NAME=? WHERE ID=?').run('Đăng nhập',shared.MODEL_ELEMENT_ID);
  setModelText(shared.MODEL_ELEMENT_ID,replace(str(getModel(shared.MODEL_ELEMENT_ID).DEFINITION),'Đăng nhập Người tìm việc','Đăng nhập'));
  setShapeText(shared.ID,replace(str(getShape(shared.ID).DEFINITION),'Đăng nhập Người tìm việc','Đăng nhập'));
  for(const role of ['Đăng nhập Nhà tuyển dụng','Đăng nhập Quản trị viên']){
    const old=element(auth,'UseCase',role);
    for(const row of db.prepare("SELECT e.*,m.DEFINITION MODEL_DEFINITION FROM DIAGRAM_ELEMENT e JOIN MODEL_ELEMENT m ON m.ID=e.MODEL_ELEMENT_ID WHERE e.DIAGRAM_ID=? AND e.SHAPE_TYPE='Association'").all(auth.ID)){
      if(relationEnds(row)[1]===old.MODEL_ELEMENT_ID)changeAssocTarget(row,shared);
    }
    removeElement(old);
  }

  // Remove the synchronous scoring dependency: scoring follows application events.
  for(const prefix of ['UC11','UC14']){
    const g=diagram(prefix);
    removeRelations(g,['Include'],(_,a,b)=>b==='Chấm CV bằng AI');
    removeRelations(g,['Association'],(_,a,b)=>a==='Chấm CV bằng AI'||b==='Chấm CV bằng AI');
    removeNamed(g,'UseCase','Chấm CV bằng AI');
    removeNamed(g,'Actor','Dịch vụ AI');
  }
  const overview=diagram('UC00');
  removeRelations(overview,['Association'],(_,a,b)=>
    b==='Dịch vụ AI' && ['Nộp đơn ứng tuyển','Xem kết quả đánh giá CV bằng AI'].includes(a));

  // Every optional extension must point toward its base use case.
  for(const row of db.prepare("SELECT * FROM DIAGRAM_ELEMENT WHERE SHAPE_TYPE='Extend'").all())reverseExtend(row);

  // Add approve/reject decisions to the detailed moderation diagram.
  const moderation=diagram('UC25');
  const hide=element(moderation,'UseCase','Ẩn tin vi phạm');
  const admin=element(moderation,'Actor','Quản trị viên');
  const hideLink=db.prepare("SELECT e.*,m.DEFINITION MODEL_DEFINITION FROM DIAGRAM_ELEMENT e JOIN MODEL_ELEMENT m ON m.ID=e.MODEL_ELEMENT_ID WHERE e.DIAGRAM_ID=? AND e.SHAPE_TYPE='Association'").all(moderation.ID)
    .find(row=>relationEnds(row)[1]===hide.MODEL_ELEMENT_ID);
  const approve=cloneShape(moderation,hide,'Duyệt tin tuyển dụng',760,240,'UC204');
  const reject=cloneShape(moderation,hide,'Từ chối tin tuyển dụng',760,390,'UC205');
  cloneAssociation(moderation,hideLink,admin,approve);
  cloneAssociation(moderation,hideLink,admin,reject);

  // Public functions can be used without an account.
  let nextActor=59;
  const guestAssociations={
    UC00:['Tìm kiếm tin tuyển dụng','Tìm kiếm công ty','Sử dụng trợ lý tìm việc AI'],
    UC07:['Tìm kiếm việc làm','Xem chi tiết tin tuyển dụng'],
    UC08:['Tìm kiếm công ty','Xem chi tiết công ty'],
    UC17:['Tìm việc theo tiêu chí'],
  };
  for(const [prefix,goals] of Object.entries(guestAssociations)){
    const g=diagram(prefix), seeker=element(g,'Actor','Người tìm việc');
    const guest=cloneShape(g,seeker,'Khách',prefix==='UC00'?80:220,prefix==='UC00'?220:150,'AC'+nextActor++);
    for(const goal of goals){
      const target=element(g,'UseCase',goal);
      const template=db.prepare("SELECT e.*,m.DEFINITION MODEL_DEFINITION FROM DIAGRAM_ELEMENT e JOIN MODEL_ELEMENT m ON m.ID=e.MODEL_ELEMENT_ID WHERE e.DIAGRAM_ID=? AND e.SHAPE_TYPE='Association'").all(g.ID)
        .find(row=>{const [a,b]=relationEnds(row);return a===seeker.MODEL_ELEMENT_ID&&b===target.MODEL_ELEMENT_ID});
      if(!template)throw new Error(`No candidate association to ${goal} in ${prefix}`);
      cloneAssociation(g,template,guest,target);
    }
  }

  // Make UC00 a wide four-column summary instead of a 3,110-unit single column.
  const sys=element(overview,'System','HỆ THỐNG TUYỂN DỤNG THÔNG MINH SMART JOB');
  let sysText=str(getShape(sys.ID).DEFINITION);
  for(const [k,v] of [['x',280],['y',120],['width',1800],['height',1020]])sysText=replaceTop(sysText,k,v);
  sysText=sysText.replace('@width=540;','@width=1800;');
  setShapeText(sys.ID,sysText);
  const columns=[
    ['Đăng ký tài khoản Người tìm việc','Tìm kiếm tin tuyển dụng','Tìm kiếm công ty',
     'Quản lý CV','Nộp đơn ứng tuyển','Theo dõi đơn ứng tuyển',
     'Sử dụng trợ lý tìm việc AI','Xem gợi ý việc làm AI'],
    ['Đăng nhập','Quản lý tài khoản','Xem kết quả đánh giá CV bằng AI',
     'Quản lý lịch phỏng vấn','Tham gia phỏng vấn trực tuyến',
     'Quản lý thông báo','Trao đổi tin nhắn tuyển dụng'],
    ['Đăng ký tài khoản Nhà tuyển dụng','Quản lý hồ sơ công ty',
     'Gửi yêu cầu xác minh công ty','Quản lý tin tuyển dụng',
     'Xử lý hồ sơ ứng tuyển','Mua gói dịch vụ','Thanh toán'],
    ['Quản lý người dùng','Duyệt yêu cầu xác minh công ty',
     'Kiểm duyệt tin tuyển dụng','Quản lý gói dịch vụ','Quản lý giao dịch'],
  ];
  const xs=[40,490,940,1390],starts=[70,130,70,290];
  columns.forEach((names,col)=>names.forEach((name,row)=>setPos(element(overview,'UseCase',name),xs[col],starts[col]+row*110)));
  for(const [name,x,y] of [
    ['Khách',90,280],['Người tìm việc',90,750],['Nhà tuyển dụng',2170,600],
    ['Quản trị viên',2170,910],['Dịch vụ Email',350,10],
    ['Dịch vụ Google',850,10],['Dịch vụ AI',1270,10],
    ['Dịch vụ VideoSDK',1730,10],['Cổng thanh toán VNPay',2170,250],
  ])setPos(element(overview,'Actor',name),x,y);

  for(const g of db.prepare('SELECT * FROM DIAGRAM').all())routeRelations(g);
  db.exec('COMMIT');
}catch(error){db.exec('ROLLBACK');throw error;}finally{db.close();}
console.log(destination);
