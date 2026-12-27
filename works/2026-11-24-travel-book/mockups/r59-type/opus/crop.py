import sys
from PIL import Image
f,w,h=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]);m=Image.open(f).convert('RGB');m.crop((0,0,w*2,h*2)).save(f)
