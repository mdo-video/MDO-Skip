"""Render the existing MDO Skip brand as density-specific launcher bitmaps.
Reads the canonical vector; only M/L/H/V/Q/Z path commands are supported.
No external packages required."""
import pathlib, re, struct, zlib, binascii, xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/res'
ns='{http://schemas.android.com/apk/res/android}'
vector=ET.parse(root/'drawable/mdo_skip_brand.xml').getroot()
def polygons(path):
    tokens=re.findall(r'[MLHVQZ]|-?\d+(?:\.\d+)?',path)
    i=0; polys=[]; points=[]; x=y=0
    while i<len(tokens):
        cmd=tokens[i]; i+=1
        if cmd=='Z':
            if points: polys.append(points);points=[]
            continue
        count={'M':2,'L':2,'H':1,'V':1,'Q':4}[cmd]
        a=list(map(float,tokens[i:i+count]));i+=count
        if cmd=='M':
            if points:polys.append(points)
            x,y=a;points=[(x,y)]
        elif cmd=='Q':
            ox,oy=x,y
            for k in range(1,17):
                t=k/16;u=1-t;points.append((u*u*ox+2*u*t*a[0]+t*t*a[2],u*u*oy+2*u*t*a[1]+t*t*a[3]))
            x,y=a[2:]
        else:
            if cmd=='L':x,y=a
            elif cmd=='H':x=a[0]
            elif cmd=='V':y=a[0]
            points.append((x,y))
    if points:polys.append(points)
    return polys
layers=[]
for path in vector:
    rgb=tuple(bytes.fromhex(path.attrib[ns+'fillColor'].lstrip('#')))
    layers.append((rgb,polygons(path.attrib[ns+'pathData'])))
def inside(poly,x,y):
    result=False
    for (ax,ay),(bx,by) in zip(poly,poly[1:]+poly[:1]):
        if (ay>y)!=(by>y) and x<(bx-ax)*(y-ay)/(by-ay)+ax:result=not result
    return result
def pixel(x,y,round_icon):
    if round_icon:
        if (x-54)**2+(y-54)**2>50**2:return None
        rgb=layers[0][0]
        for color,polys in layers[1:]:
            if any(inside(p,x,y) for p in polys):rgb=color
        return rgb
    rgb=None
    for color,polys in layers:
        if any(inside(p,x,y) for p in polys):rgb=color
    return rgb
def chunk(tag,data):
    return struct.pack('>I',len(data))+tag+data+struct.pack('>I',binascii.crc32(tag+data)&0xffffffff)
def png(n,round_icon):
    raw=bytearray()
    for y in range(n):
        raw.append(0)
        for x in range(n):
            colors=[c for sy in range(3) for sx in range(3) if (c:=pixel((x+(sx+.5)/3)*108/n,(y+(sy+.5)/3)*108/n,round_icon)) is not None]
            raw.extend([round(sum(c[j] for c in colors)/len(colors)) if colors else 0 for j in range(3)]+[round(255*len(colors)/9)])
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',n,n,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
for density,n in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    folder=root/('mipmap-'+density);folder.mkdir(exist_ok=True)
    for name,round_icon in [('mdo_skip_dock',False),('mdo_skip_dock_round',True)]:
        (folder/(name+'.png')).write_bytes(png(n,round_icon))
print('MDO Skip: 10 launcher bitmaps generated from canonical brand')
