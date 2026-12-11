package com.nexaai.app

/** A small offline WebGL viewer for STL, OBJ, GLB and glTF models. Drag to rotate, pinch to zoom, double tap to reset. */
object Viewer3D {
  val ext = setOf("stl", "obj", "glb", "gltf")

  fun page(b64: String, ext: String): String = PAGE.replace("@EXT@", ext).replace("@B64@", b64)

  private const val PAGE = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
<style>html,body{margin:0;height:100%;background:#0b0b0e;overflow:hidden;font-family:sans-serif}canvas{width:100%;height:100%;display:block;touch-action:none}#m{position:fixed;left:14px;bottom:14px;color:#8d8d99;font-size:13px}</style></head>
<body><canvas id="c"></canvas><div id="m">Loading model</div><script>
var EXT="@EXT@",B64="@B64@";
function bytes(){var s=atob(B64),u=new Uint8Array(s.length);for(var i=0;i<s.length;i++)u[i]=s.charCodeAt(i);return u}
function parseSTL(u){var dv=new DataView(u.buffer,u.byteOffset,u.byteLength),n=dv.getUint32(80,true);
if(84+n*50===u.byteLength){var p=new Float32Array(n*9);for(var i=0;i<n;i++){var o=84+i*50+12;for(var k=0;k<9;k++)p[i*9+k]=dv.getFloat32(o+k*4,true)}return p}
var t=new TextDecoder().decode(u),m=t.match(/vertex\s+\S+\s+\S+\s+\S+/g)||[],q=new Float32Array(m.length*3);
m.forEach(function(a,i){var s=a.split(/\s+/);q[i*3]=+s[1];q[i*3+1]=+s[2];q[i*3+2]=+s[3]});return q}
function parseOBJ(u){var t=new TextDecoder().decode(u),v=[],out=[];t.split("\n").forEach(function(l){var a=l.trim().split(/\s+/);
if(a[0]==="v")v.push([+a[1],+a[2],+a[3]]);else if(a[0]==="f"){var idx=a.slice(1).map(function(s){var i=parseInt(s.split("/")[0]);return i<0?v.length+i:i-1});
for(var k=1;k<idx.length-1;k++)[idx[0],idx[k],idx[k+1]].forEach(function(j){var q=v[j]||[0,0,0];out.push(q[0],q[1],q[2])})}});return new Float32Array(out)}
function parseGLB(u,isG){var json,bin;if(isG){json=JSON.parse(new TextDecoder().decode(u))}else{var dv=new DataView(u.buffer,u.byteOffset,u.byteLength),o=12;
while(o<u.byteLength){var len=dv.getUint32(o,true),type=dv.getUint32(o+4,true),ch=u.subarray(o+8,o+8+len);
if(type===0x4E4F534A)json=JSON.parse(new TextDecoder().decode(ch));else if(type===0x004E4942)bin=ch;o+=8+len}}
var bufs=(json.buffers||[]).map(function(b,i){if(i===0&&bin)return bin;if(b.uri&&b.uri.indexOf("data:")===0){var s=atob(b.uri.split(",")[1]),r=new Uint8Array(s.length);for(var k=0;k<s.length;k++)r[k]=s.charCodeAt(k);return r}return null});
function acc(ix){var a=json.accessors[ix],bv=json.bufferViews[a.bufferView],b=bufs[bv.buffer],off=(bv.byteOffset||0)+(a.byteOffset||0),
comp={5120:1,5121:1,5122:2,5123:2,5125:4,5126:4}[a.componentType],nc={SCALAR:1,VEC2:2,VEC3:3,VEC4:4}[a.type],stride=bv.byteStride||comp*nc,
d=new DataView(b.buffer,b.byteOffset,b.byteLength),out=new Array(a.count*nc);
for(var i2=0;i2<a.count;i2++)for(var c=0;c<nc;c++){var p=off+i2*stride+c*comp,ct=a.componentType;
out[i2*nc+c]=ct===5126?d.getFloat32(p,true):ct===5125?d.getUint32(p,true):ct===5123?d.getUint16(p,true):ct===5122?d.getInt16(p,true):ct===5121?d.getUint8(p):d.getInt8(p)}return out}
var out=[];(json.meshes||[]).forEach(function(m){m.primitives.forEach(function(pr){if(pr.mode!==undefined&&pr.mode!==4)return;
var P=acc(pr.attributes.POSITION),I=pr.indices!==undefined?acc(pr.indices):null,n=I?I.length:P.length/3;
for(var k=0;k<n;k++){var j=I?I[k]:k;out.push(P[j*3],P[j*3+1],P[j*3+2])}})});return new Float32Array(out)}
(function(){var msg=document.getElementById("m");try{
var u=bytes(),pos=EXT==="stl"?parseSTL(u):EXT==="obj"?parseOBJ(u):parseGLB(u,EXT==="gltf");
if(!pos.length)throw new Error("No triangles found in this file");
var mn=[1e9,1e9,1e9],mx=[-1e9,-1e9,-1e9],i,k;for(i=0;i<pos.length;i+=3)for(k=0;k<3;k++){mn[k]=Math.min(mn[k],pos[i+k]);mx[k]=Math.max(mx[k],pos[i+k])}
var ctr=[(mn[0]+mx[0])/2,(mn[1]+mx[1])/2,(mn[2]+mx[2])/2],sc=2/Math.max(mx[0]-mn[0],mx[1]-mn[1],mx[2]-mn[2],1e-9);
for(i=0;i<pos.length;i+=3)for(k=0;k<3;k++)pos[i+k]=(pos[i+k]-ctr[k])*sc;
var nor=new Float32Array(pos.length);for(i=0;i<pos.length;i+=9){var ax=pos[i+3]-pos[i],ay=pos[i+4]-pos[i+1],az=pos[i+5]-pos[i+2],bx=pos[i+6]-pos[i],by=pos[i+7]-pos[i+1],bz=pos[i+8]-pos[i+2],
nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx,l=Math.sqrt(nx*nx+ny*ny+nz*nz)||1;for(k=0;k<3;k++){nor[i+k*3]=nx/l;nor[i+k*3+1]=ny/l;nor[i+k*3+2]=nz/l}}
var cv=document.getElementById("c"),gl=cv.getContext("webgl");if(!gl)throw new Error("WebGL is not available on this phone");
function sh(t,s){var o=gl.createShader(t);gl.shaderSource(o,s);gl.compileShader(o);return o}
var pg=gl.createProgram();gl.attachShader(pg,sh(gl.VERTEX_SHADER,"attribute vec3 p,n;uniform mat4 m;varying vec3 v;void main(){v=n;gl_Position=m*vec4(p,1.0);}"));
gl.attachShader(pg,sh(gl.FRAGMENT_SHADER,"precision mediump float;varying vec3 v;uniform mat3 r;void main(){vec3 n=normalize(r*v);float d=abs(n.z)*0.65+abs(n.y)*0.2+0.25;gl_FragColor=vec4(vec3(0.62,0.58,1.0)*d,1.0);}"));
gl.linkProgram(pg);gl.useProgram(pg);
function buf(a,name){var b=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,b);gl.bufferData(gl.ARRAY_BUFFER,a,gl.STATIC_DRAW);var l=gl.getAttribLocation(pg,name);gl.enableVertexAttribArray(l);gl.vertexAttribPointer(l,3,gl.FLOAT,false,0,0)}
buf(pos,"p");buf(nor,"n");gl.enable(gl.DEPTH_TEST);
var yaw=0.6,pitch=0.4,zoom=3.2,def=[0.6,0.4,3.2],ptr={},last=0;
function draw(){var w=cv.clientWidth*devicePixelRatio,h=cv.clientHeight*devicePixelRatio;if(cv.width!==w||cv.height!==h){cv.width=w;cv.height=h}gl.viewport(0,0,w,h);gl.clearColor(0.043,0.043,0.055,1);gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
var cy=Math.cos(yaw),sy=Math.sin(yaw),cp=Math.cos(pitch),sp=Math.sin(pitch);
var R=[cy,sy*sp,-sy*cp, 0,cp,sp, sy,-cy*sp,cy*cp];
var a=w/h,f=1/Math.tan(0.4),nr=0.1,fr=20,P=[f/a,0,0,0, 0,f,0,0, 0,0,(fr+nr)/(nr-fr),-1, 0,0,2*fr*nr/(nr-fr),0];
var M=[R[0],R[3],R[6],0, R[1],R[4],R[7],0, R[2],R[5],R[8],0, 0,0,-zoom,1],o=new Array(16);
for(var c=0;c<4;c++)for(var r=0;r<4;r++){var s=0;for(var k2=0;k2<4;k2++)s+=P[k2*4+r]*M[c*4+k2];o[c*4+r]=s}
gl.uniformMatrix4fv(gl.getUniformLocation(pg,"m"),false,new Float32Array(o));gl.uniformMatrix3fv(gl.getUniformLocation(pg,"r"),false,new Float32Array([R[0],R[3],R[6],R[1],R[4],R[7],R[2],R[5],R[8]]));
gl.drawArrays(gl.TRIANGLES,0,pos.length/3)}
function loop(){draw();requestAnimationFrame(loop)}loop();
cv.addEventListener("pointerdown",function(e){cv.setPointerCapture(e.pointerId);ptr[e.pointerId]=[e.clientX,e.clientY];var n=Date.now();if(n-last<300){yaw=def[0];pitch=def[1];zoom=def[2]}last=n});
cv.addEventListener("pointerup",function(e){delete ptr[e.pointerId]});cv.addEventListener("pointercancel",function(e){delete ptr[e.pointerId]});
cv.addEventListener("pointermove",function(e){var p=ptr[e.pointerId];if(!p)return;var ids=Object.keys(ptr);
if(ids.length===1){yaw+=(e.clientX-p[0])*0.01;pitch=Math.max(-1.5,Math.min(1.5,pitch+(e.clientY-p[1])*0.01))}
else if(ids.length===2){var o2=ptr[ids[0]==e.pointerId?ids[1]:ids[0]],d0=Math.hypot(p[0]-o2[0],p[1]-o2[1]),d1=Math.hypot(e.clientX-o2[0],e.clientY-o2[1]);if(d0>0)zoom=Math.max(1.2,Math.min(12,zoom*d0/d1))}
ptr[e.pointerId]=[e.clientX,e.clientY]});
cv.addEventListener("wheel",function(e){zoom=Math.max(1.2,Math.min(12,zoom*(1+e.deltaY*0.001)))});
msg.textContent=(pos.length/9|0)+" triangles. Drag to rotate, pinch to zoom, double tap to reset.";
}catch(e){document.getElementById("m").textContent="Can't show this model: "+e.message}})();
</script></body></html>"""
}
