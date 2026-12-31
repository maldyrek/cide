from PIL import Image,ImageDraw
im=Image.new('RGB',(768,768),'#6d28d9');d=ImageDraw.Draw(im);E=d.ellipse;P=d.polygon
E((170,70,530,650),'#14101c')            # body
E((235,300,465,625),'white')
for x in(255,355):E((x,150,x+90,265),'white')
for x in(305,365):E((x,190,x+38,236),'black')
P([(275,262),(440,252),(385,345)],'#f59e0b');E((310,285,420,335),'#7c2d12')
for x in(150,350):E((x,610,x+190,695),'#f59e0b')
# cake
d.rounded_rectangle((370,440,710,650),30,'#f9d5a7');d.rounded_rectangle((370,420,710,500),35,'#f9a8d4')
E((375,405,455,480),'#6d28d9');E((420,380,480,435),'#6d28d9')   # bite
d.arc((500,495,610,625),45,315,fill='#4c1d95',width=28)
E((150,350,260,520),'#14101c');E((340,400,440,470),'#14101c') # flippers
for x,y in((455,375),(340,375),(490,350)):E((x,y,x+16,y+16),'#f9d5a7')  # crumbs
im=im.resize((192,192),Image.LANCZOS);im.save('res/mipmap-xxxhdpi/icon.png');im.save('assets/icon.png')
