#version 300 es
precision highp float;
// The backgrounds without a road. q: design units, the screen is 1250 x 750. t: seconds, stands still when motion is off.
in vec2 q;out vec4 O;
uniform sampler2D a,b,c1,c2;
uniform int mode;           // 1 sky, 2 terrain, 3 sound bars, 4 glow, 5 dial
uniform float t,mixed,cloud,rain,night,share;
uniform vec2 dial;          // Centre of the speedometer.
uniform bool dark;
uniform float zoom;         // Above 1 on a screen higher than the pictures. The bottom edge stays where it is.
vec2 near(){return (q-vec2(625.,750.))/zoom+vec2(625.,750.);}
float hash(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
vec2 fit(vec2 d,float s){return ((near()-vec2(625.,375.)-d)/s)/vec2(1250.,750.)+.5;}
float blob(vec2 p,float r){float d=max(0.,1.-length(near()-p)/r);return d*d*(3.-2.*d);}
vec3 sky(){
 vec2 q=near();
 vec2 v=fit(vec2(sin(t*.04)*14.,0.),1.05);
 vec3 c=mix(texture(a,v).rgb,texture(b,v).rgb,mixed);
 float fade=smoothstep(430.,250.,q.y);
 vec4 k=texture(c1,vec2((q.x+t*9.)/1700.,(q.y+100.)/420.)),l=texture(c2,vec2((q.x+t*17.)/1700.+.4,(q.y+10.)/420.));
 float in1=step(0.,q.y+100.)*step(q.y+100.,420.),in2=step(0.,q.y+10.)*step(q.y+10.,420.);
 c=mix(c,k.rgb,k.a*in1*cloud*.5*fade);c=mix(c,l.rgb,l.a*in2*cloud*.38*fade);
 if(night>.01){vec2 g=floor(q/38.),f=fract(q/38.);float h=hash(g);vec2 p=vec2(hash(g+7.),hash(g+13.))*.8+.1;
  c+=smoothstep(.055,.0,length(f-p))*step(.80,h)*max(0.,sin(t*(.5+h)+h*90.))*night*smoothstep(340.,200.,q.y);}
 if(rain>.01)for(int i=0;i<3;i++){float n=float(i),s=70.+n*34.;vec2 p=q/vec2(1250.,750.);p.x+=p.y*.06+n*.17;float r=floor(p.x*s),h=hash(vec2(r,n*71.));
  float y=fract(p.y*(1.1+h*.6)-t*(1.1+h*.5+n*.25)+h*9.);c+=vec3(.55,.63,.72)*smoothstep(.93,.99,y)*(1.-smoothstep(.99,1.,y))*step(.45,h)*smoothstep(.10,.02,abs(fract(p.x*s)-.5))*rain*(.42-n*.09);}
 return c;}
vec3 terrain(){
 vec3 tex=texture(a,fit(vec2(sin(t*.05)*60.,cos(t*.04)*30.),1.14)).rgb;
 vec3 c=dark?tex:mix(vec3(.93,.965,.975),vec3(dot(tex,vec3(.33)))*vec3(1.5,1.8,1.9),.35);
 float y=q.y+120.-sin(q.x*.0052+t*.12+q.y*.0056)*62.-sin(q.x*.012-t*.08+q.y*.0103)*24.,i=floor(y/30.+.5),w=fwidth(y);
 float line=1.-smoothstep(.9,.9+w*1.3,abs(y-i*30.)),big=1.-step(.5,abs(mod(i,5.)));
 return mix(c,dark?vec3(.38,.77,.89):vec3(0.,.38,.51),line*mix(.22,.62,big));}
// Aluminium fins on the floor of a studio, lit from behind. share: how much sound there is.
float lift(float i){float s=sin(i*.31+t*1.6)*.5+sin(i*.13-t*1.05)*.3+sin(i*.83+t*3.1)*.2;return pow(.5+.5*s,1.7)*(.80+.20*pow(.5+.5*sin(t*5.6+i*.05),4.));}
vec4 fin(vec2 p,float soft){            // p.y: height above the floor. Colour and cover.
 float i=floor(p.x/19.),v=lift(i),h=12.+share*v*262.,x=mod(p.x,19.)-9.5,n=clamp(x/5.5,-1.,1.);
 vec2 d=abs(vec2(x,p.y-h*.5))-vec2(0.,h*.5-5.5);float cover=1.-smoothstep(5.5-soft,5.5+soft,length(max(d,0.)));
 float m=texture(b,vec2(i*.137+n*.02,p.y/900.+i*.31)).r,back=exp(-abs(p.x-663.)/330.);
 float shine=exp(-pow((n-sin(t*.5+i*.16)*.7)*2.2,2.)),rim=pow(abs(n),4.);
 vec3 k=dark?vec3(.055,.065,.08)+vec3(.62,.67,.73)*(m*.35+.65)*(shine*(.30+.75*v*share)+rim*(.18+back*.7))*(.40+.60*p.y/h):vec3(.30,.33,.37)*(.75+m*.3)+vec3(.55)*shine*(.35+.4*v*share)+rim*.12;
 float tip=smoothstep(h-15.,h-2.,p.y)*share*(.25+.75*v);
 return vec4(mix(k,dark?vec3(.36,.74,1.):vec3(0.,.45,.86),tip),cover);}
vec3 bars(){
 const float floorY=389.;
 float hz=dark?.662:.681;vec3 c=texture(a,(q-vec2(625.-768.*zoom,floorY-hz*953.*zoom))/vec2(1600.,953.)/zoom).rgb;
 if(dark)c*=.62+.38*smoothstep(0.,1.,share);
 float up=floorY-q.y;
 if(up>-1.){vec4 f=fin(vec2(q.x,up),.7);c=mix(c,f.rgb,f.a);}
 else{float dn=-up;vec4 f=fin(vec2(q.x,dn),1.+dn*.05);c=mix(c,f.rgb,f.a*(dark?.42:.26)*exp(-dn/75.));}
 return c;}
vec3 glow(){
 float s=t*.16;vec3 tex=texture(a,fit(vec2(sin(s)*70.,cos(s*.7)*35.),1.18)).rgb;
 vec3 c=dark?tex:mix(vec3(.93,.955,.975),1.-(1.-tex)*.25,.35);
 vec3 g1=dark?vec3(.06,.32,.55):vec3(-.20,-.09,-.01);
 c+=g1*blob(vec2(300.+sin(s)*220.,640.+cos(s*.8)*90.),480.)*(.5+.3*sin(s*2.1));
 c+=(dark?vec3(.03,.20,.24):vec3(-.16,-.05,-.03))*blob(vec2(820.+cos(s*.7)*190.,90.+sin(s)*70.),430.)*.6;
 return c;}
float ring(float d,float r,float w){return 1.-smoothstep(w*.5-1.,w*.5+1.,abs(d-r));}
vec3 rings(){
 vec3 c=dark?mix(vec3(.09,.098,.11),vec3(.03,.035,.04),(q.x/1250.+q.y/750.)*.5):mix(vec3(.984,.988,.992),vec3(.875,.898,.918),(q.x/1250.+q.y/750.)*.5);
 vec2 p=q-dial;float d=length(p),an=mod(atan(p.y,p.x)-2.35619,6.28318),in1=step(an,4.71239);
 vec3 line=dark?vec3(1.):vec3(.055,.075,.09),on=dark?vec3(.055,.424,.706):vec3(.345,.706,.96),tip=dark?vec3(.30,.71,1.):vec3(0.,.41,.76);
 c=mix(c,dark?vec3(.14,.16,.18):vec3(.765,.808,.843),ring(d,410.,110.)*in1);
 c=mix(c,on,ring(d,410.,110.)*step(an,4.71239*share));
 c=mix(c,line,ring(d,325.,16.)*in1*step(fract(an*325./14.),.15)*.24);
 c=mix(c,line,ring(d,520.,20.)*step(fract(an*520./16.),.13)*.24);
 c=mix(c,line,ring(d,600.,1.5)*.24);
 float s=mod(t*.35-an,6.28318);c=mix(c,tip,ring(d,520.,20.)*exp(-s*3.4)*.8);
 c=mix(c,tip,ring(d,600.,4.)*step(mod(an+t*.21,6.28318),.3));
 return c;}
void main(){vec3 c=mode==1?sky():mode==2?terrain():mode==3?bars():mode==4?glow():rings();O=vec4(c+(hash(q+fract(t))-.5)/220.,1.);}
