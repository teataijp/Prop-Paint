#!/usr/bin/env python3
"""Hangs, stands and mounts every shared piece in a plain hall (out/common_map) and lets fit.py look at it. Must print PASS."""
import sys, os, json; ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path[:0] = [ROOT + '/tools/preview']
import build as B
b=B.Build(); b.fill(0,0,0,70,0,50,'smooth_stone'); b.fill(0,1,0,70,9,0,'white_concrete'); b.fill(0,10,0,70,10,50,'spruce_planks')
S=ROOT + '/src/main/resources/assets/paintedprophunt/scenery/common/'
sc=[]; i=j=w=w2=0
for f in sorted(os.listdir(S)):
    n=f[:-5]; m='common/'+n
    if n.startswith(('cloud','balloon')): sc.append(dict(mesh=m,pos=[3+(len(sc)%8)*4,14,40],motion=dict(type='bob'))) if n.startswith('cloud') else sc.append(dict(mesh=m,pos=[4+w*3,1,30])); w+=1
    elif n.startswith(('lamp','bunting')) or n=='spotlight': sc.append(dict(mesh=m,pos=[5+j%7*9,10,20+j//7*5])); j+=1
    elif n.startswith(('frame','clock')) or n=='arrow_sign': sc.append(dict(mesh=m,pos=[3+i*4.6,3,1])); i+=1
    elif n.startswith('velvet'): x=5+len(sc)%40; z=44+2*(n[-1]=='3')+4*(n[-1]=='e'); l=3 if n[-1]=='3' else 2; sc+= [dict(mesh=m,pos=[20,1,z]),dict(mesh='common/stanchion',pos=[20-l/2,1,z]),dict(mesh='common/stanchion',pos=[20+l/2,1,z])]
    else: sc.append(dict(mesh=m,pos=[4+w2%13*5,1,6+w2//13*5])); w2+=1
d=ROOT + '/out/common_map'; os.makedirs(d+'/pieces',exist_ok=True); b.save(d+'/pieces/a.nbt',(0,0,0),(70,10,50))
json.dump(dict(format=1,id='x:common',pieces=[dict(file='pieces/a.nbt',origin=[0,0,0])],bounds={'from':[0,0,0],'to':[70,20,50]},scenery=sc),open(d+'/map.json','w'))
import subprocess; sys.exit(subprocess.call([sys.executable, ROOT + '/tools/preview/fit.py', '--map', d, '--strict']))
