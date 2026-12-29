#version 300 es
precision highp float;in vec2 q;out vec4 O;uniform sampler2D sky,sky2,road,nor;uniform float sm;uniform vec4 m;uniform vec3 o,amb;uniform vec4 air,sun;uniform vec3 sc,tint;uniform float brake;
const float F=1166.,H=1.8,HZ=300.;
vec3 skyAt(vec2 p,float b){float up=(HZ-p.y)/375.;if(up>.6)up=.6+.4*(1.-exp((.6-up)/.4));vec2 v=vec2((p.x-640.)/1875.+.5+m.z,clamp(1.-up,0.,.995));return mix(texture(sky,v,b).rgb,texture(sky2,v,b).rgb,sm);}
vec3 far(float x){vec3 s=vec3(0.);for(int i=-2;i<3;i++){vec2 v=vec2((x+float(i)*90.-640.)/1875.+.5+m.z,.80);s+=mix(textureLod(sky,v,7.).rgb,textureLod(sky2,v,7.).rgb,sm);}return s*.2;}
float pools(float u,float w){float a=mod(w+17.,34.)-17.,b=mod(w,34.)-17.;return exp(-(a*a/70.+(u+5.5)*(u+5.5)/26.))+exp(-(b*b/70.+(u-5.5)*(u-5.5)/26.));}
float hash(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
void main(){float k=m.x;vec3 c=skyAt(q,0.),fog=far(q.x)*(1.+air.z*1.6)+vec3(.10,.11,.13)*smoothstep(120.,40.,air.y)*(.4+amb*2.);vec3 L=amb+sc*sun.z*sun.w*.30+vec3(.55,.62,.8)*air.z;
 vec2 sd=q-sun.xy;float sr=length(sd),ang=atan(sd.y,sd.x),ray=.5+.25*sin(ang*13.+o.z*.05)+.25*sin(ang*29.-o.z*.07);float lum=dot(c,vec3(.33));
 vec2 hv=vec2((q.x-640.)/1875.+.5+m.z,1.-(HZ-158.)/375.);float above=dot(mix(textureLod(sky,hv,5.).rgb,textureLod(sky2,hv,5.).rgb,sm),vec3(.33));float open=q.y>HZ?0.:smoothstep(.80,.92,lum/max(above,.02))*(1.-smoothstep(212.,236.,q.y));vec3 glow=sc*sun.z*(exp(-sr/60.)*.75*(.25+.75*open)+exp(-sr/230.)*(.34+.20*ray)*(.35+.65*sun.w)+exp(-abs(sd.y)/70.)*exp(-abs(sd.x)/520.)*.22*sun.w);
 c=1.-(1.-c)*(1.-min(glow*(.55+.6*lum),.96));c=mix(c,mix(vec3(1.),sc,.18),(1.-smoothstep(20.,24.,sr))*sun.z*.95*open);fog=1.-(1.-fog)*(1.-sc*sun.z*sun.w*.30*exp(-abs(sd.x)/420.));float haze=smoothstep(200.,40.,air.y);c*=1.+air.z*1.5*(.6+.4*sin(q.x*.006+m.y));c=mix(c,fog,haze*(.25+.75*smoothstep(60.,HZ,q.y)));const vec3 warm=vec3(1.,.74,.44);
 if(q.y>HZ+.4){float z=F*H/(q.y-HZ),x=(q.x-640.)*z/F,u=x-k*z*z*.5,w=z+m.y,px=z/F,pz=z*z/(F*H);
  float dirt=smoothstep(8.6,9.4,abs(u));vec2 t=vec2(u,w)/3.2;float sm=min(m.w/3.6*.016,1.4)/3.2;vec3 a=vec3(0.);for(int i=0;i<4;i++)a+=texture(road,t+vec2(0.,sm*(float(i)/4.-.4))).rgb;a=pow(a*.25,vec3(2.2))*.55;
  float big=texture(road,t*.07).g;vec3 n=texture(nor,t).xyz*2.-1.;n.xy*=exp(-z*.045)*(1.-min(m.w/220.,.6));
  float aa=max(px,.004),line=0.,edge=1.-smoothstep(.07,.07+aa,abs(abs(u)-5.25)),mid=1.-smoothstep(.06,.06+aa,abs(abs(u)-1.75));
  float dw=mod(w,12.),blur=max(pz*.6,min(m.w/3.6*.016,2.));line=max(edge,mid*smoothstep(0.,blur+.01,dw)*(1.-smoothstep(4.5-blur*.5,4.5+blur*.5+.01,dw)));line*=.72+.28*big;
  a=mix(a,vec3(.62),line*.85*(1.-dirt));a=mix(a,vec3(.018,.028,.014)*(.6+big),dirt);
  float beam=smoothstep(9.,17.,z)*exp(-z/34.)*(exp(-pow((u)/(1.4+z*.075),2.))),lp=pools(u,w)*o.y*smoothstep(240.,60.,z);
  vec3 l=L*1.15*(1.+1.5*smoothstep(.45,1.,amb.g))+warm*lp*1.45+vec3(.95,.98,1.)*beam*2.1;c=a*l;
  float pud=smoothstep(.62-.22*air.w,.70-.16*air.w,texture(road,t*.045+.31).r*.6+texture(road,t*.11).g*.55)*air.w*(1.-dirt);n.xy*=1.-pud*.9;
  if(air.x>.03&&z<34.){vec2 g=vec2(u,w)*2.4,id=floor(g);float h=hash(id),ph=fract(o.z*1.6+h*7.),rd=length(fract(g)-.5-.18*vec2(sin(h*40.),cos(h*70.)))*2.;float ring=smoothstep(.16,.0,abs(rd-ph))*(1.-ph)*step(h,.55*air.x);n.xy+=ring*.9;c+=0.;a+=vec3(.10,.11,.13)*ring*smoothstep(34.,8.,z);}
  a*=1.-.35*o.x*(1.-dirt);float wet=min(1.,o.x*(.45+.55*smoothstep(.30,.62,big))+pud*.8)*(1.-dirt),fr=mix(.05,.85,pow(1.-clamp(H/sqrt(z*z+H*H),0.,1.),3.));
  vec2 r=vec2(q.x+n.x*60.,2.*HZ-q.y-n.y*70.);r.y=clamp(r.y,0.,HZ-2.);c+=pow(skyAt(r,2.5),vec3(1.7))*fr*wet*1.05;
  float sx=abs(q.x-sun.x+n.x*50.)/(16.+(q.y-HZ)*.16);c+=sc*sun.z*(.25+.75*sun.w)*exp(-sx*sx)*(.10+wet*.95)*(.35+.65*smoothstep(.25,.6,big))*exp(-(q.y-HZ)/330.)*(1.-dirt);
  c+=sc*sun.z*sun.w*.16*pow(max(0.,1.-abs(n.x)),4.)*exp(-abs(sd.x)/300.)*(1.-dirt)*(.3+big);
  float sp=pow(clamp(1.-length(n.xy-vec2(0.,.18)),0.,1.),9.);c+=warm*sp*lp*wet*.30;
  c+=vec3(1.,.05,.02)*(.10+.35*brake)*exp(-(u*u/1.6))*smoothstep(4.2,6.6,z)*smoothstep(8.5,6.4,z)*(.4+wet);
  c=mix(c,pow(fog,vec3(1.35))*.9,1.-exp(-pow(z/air.y,1.6)));c=c/(1.+c*.35);c=pow(max(c,0.),vec3(1./2.2));c=mix(c,skyAt(vec2(q.x,HZ-3.),3.),smoothstep(HZ+16.,HZ,q.y)*.85*dirt);}
 float A=(q.x-640.)/F;for(int i=0;i<2;i++){float R=i==0?-8.7:8.7,D=A*A-2.*k*R;if(D<0.)continue;float den=A+sign(R)*sqrt(D);float z=2.*R/den;if(z<2.||z>260.)continue;float y=H-(q.y-HZ)*z/F,w=z+m.y,e=z/F;
  float rail=smoothstep(.42-e,.42+e,y)*(1.-smoothstep(.76-e,.76+e,y)),post=smoothstep(0.,e,y)*(1.-smoothstep(.72,.72+e,y))*(1.-smoothstep(.07,.07+z*z/(F*4.),abs(mod(w,4.)-2.)));if(max(rail,post)<.01)continue;
  float g=(y-.42)/.34,prof=.45+.55*abs(sin(g*6.28+.6));vec3 s=vec3(.34,.37,.41)*(L*1.6+warm*(pow(.5+.5*cos((w+(i==0?0.:17.))/17.*3.14159),2.)*.9+.12)*o.y)*(rail>.01?prof:.35);
  s+=vec3(1.,.45,.12)*(1.-smoothstep(.05,.05+e,length(vec2((mod(w,8.)-4.)*.5,y-.6))))*.9;s=mix(s,pow(fog,vec3(1.35))*.9,1.-exp(-pow(z/air.y,1.6)));c=mix(c,pow(s,vec3(1./2.2)),max(rail,post*.9)*smoothstep(2.,5.,z));}
 c*=tint;O=vec4(c+(hash(q+o.z)-.5)/200.,1.);}
