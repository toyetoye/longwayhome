package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelCache;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.RenderableProvider;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider;
import com.badlogic.gdx.graphics.g3d.utils.DepthShaderProvider;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.MeshBuilder;
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.badlogic.gdx.utils.BufferUtils;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

/** Actual GLES2-compatible 3D world shared by Android live wallpaper and desktop. */
public final class JourneyApplication extends ApplicationAdapter {
    private final JourneyPlatform platform;
    private final JourneySimulation simulation = new JourneySimulation();
    private final HashMap<String,Model> models = new HashMap<String,Model>();
    private final HashMap<String,Array<ModelInstance>> pools = new HashMap<String,Array<ModelInstance>>();
    private final HashMap<String,Integer> poolUsed = new HashMap<String,Integer>();
    private final Array<ModelInstance> world = new Array<ModelInstance>();
    private final Array<ModelInstance> moving = new Array<ModelInstance>();
    private final Array<ModelInstance> rain = new Array<ModelInstance>();
    private final Array<ModelInstance> contactShadows = new Array<ModelInstance>();
    private final Array<ModelInstance> lightPools = new Array<ModelInstance>();
    private final ModelBuilder builder = new ModelBuilder();
        private final Vector3 focus = new Vector3(), focusTarget = new Vector3(), cameraTarget = new Vector3(), shadowCenter=new Vector3(), cullCenter=new Vector3();
    private final Color sky=new Color(), ambient=new Color(), groundBounce=new Color();
    private ModelBatch batch, depthBatch;
    private ScenicShaderProvider scenicShaders;
    private Texture shadowBlobTexture, lightPoolTexture;
    private Model contactShadowModel, lampPoolModel, headlightPoolModel, brakePoolModel;
    private float wetness;
    private float humanX,humanZ,humanYaw,humanSin,humanCos,humanScale,humanBase;
    private int visibleTrees, visiblePeople;
    private final ArrayList<TreeVisual> buildingTrees = new ArrayList<>();
    private final ArrayList<Vector3> buildingLamps = new ArrayList<>();
    private final ArrayList<Model> buildingModels = new ArrayList<>();
    private final Vector3 segmentA=new Vector3(),segmentB=new Vector3(),segmentDirection=new Vector3();
    private final Quaternion segmentRotation=new Quaternion();
    private final Array<Material> windowMaterials=new Array<>();
    private static final String[] LEAVES={"547451","64845a","789363","4a6c51","8a9f6e"};
    private static final String[] SHIRTS={"a95f4f","d8bc79","557b8b","eee4cd","71886a","665d79","c18459","386a66"};
    private static final String[] SKINS={"d5a27b","b9815f","84583f","68472f","edc3a0"};
    private static final String[] TROUSERS={"3d4c56","666959","555361"};
    private static final class TreeVisual {
        final float x,z,scale; final boolean pine; final long seed; final String color;
        TreeVisual(float x,float z,float scale,boolean pine,long seed,String color){this.x=x;this.z=z;this.scale=scale;this.pine=pine;this.seed=seed;this.color=color;}
    }
    private final LinkedHashMap<Integer, WorldTile> tiles = new LinkedHashMap<Integer, WorldTile>();
    private VehicleModels vehicles;
    private PerspectiveCamera camera;
    private Environment environment;
    private DirectionalLight sun;
    private DirectionalShadowLight shadow;
    private PointLight headlight;
    private boolean created=false, disposed=false, firstCamera=true;
    private double origin=0;
    private float saveClock=0, statusClock=0, night=0;
    private int cacheBuilds=0, maxTiles=0, actualDepthBits=0;
    private List<JourneySimulation.Station> nearbyStations;
    private JourneyPlatform.Snapshot snapshot;
    private long lastAndroidFrameNanos=0;
    private static final long ATTR=VertexAttributes.Usage.Position|VertexAttributes.Usage.Normal;
    private static final String GRASS="81966f", ROAD="485257", CREAM="dedcc4", RED="aa614c", GLASS="36525d", DARK="29464b";

    public JourneyApplication(JourneyPlatform platform){if(platform==null)throw new IllegalArgumentException("platform required");this.platform=platform;}
    public JourneySimulation getSimulation(){return simulation;}
    /** Call on the GL/render thread (e.g. via Gdx.app.postRunnable). */
    public void checkpoint(){platform.save(simulation.toJson());saveClock=0;}
    @Override public void create(){
        simulation.restore(platform.load());
        snapshot=platform.snapshot();
        scenicShaders=new ScenicShaderProvider();
        batch=new ModelBatch(scenicShaders);
        wetness=snapshot.weatherMode==2?1:0;
        environment=new Environment();
        vehicles=new VehicleModels();
        environment.set(new ColorAttribute(ColorAttribute.AmbientLight,.65f,.67f,.59f,1));
        try {shadow=new RecoverableShadowLight(1024,1024,76,76,1,145);shadow.set(1f,.92f,.73f,-.6f,-1f,-.35f);sun=shadow;depthBatch=new ModelBatch(new DepthShaderProvider());environment.add(shadow);environment.shadowMap=shadow;}
        catch(RuntimeException e){shadow=null;sun=new DirectionalLight().set(1,.92f,.73f,-.6f,-1f,-.35f);environment.add(sun);platform.report("Shadow map unavailable; using directional lighting");}
        headlight=new PointLight().set(1f,.83f,.48f,0,1,0,0);environment.add(headlight);
        shadowBlobTexture = new Texture(new RadialTextureData(64, false));
        shadowBlobTexture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        lightPoolTexture = new Texture(new RadialTextureData(64, true));
        lightPoolTexture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        contactShadowModel = buildDecalModel(shadowBlobTexture, 1f, 1f, 1f, false);
        lampPoolModel = buildDecalModel(lightPoolTexture, 1.0f, 0.78f, 0.42f, true);
        headlightPoolModel = buildDecalModel(lightPoolTexture, 1.0f, 0.92f, 0.74f, true);
        brakePoolModel = buildDecalModel(lightPoolTexture, 1.0f, 0.18f, 0.08f, true);
        camera=new PerspectiveCamera(44,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());camera.near=3f;camera.far=240;
        IntBuffer depth=BufferUtils.newIntBuffer(1);Gdx.gl.glGetIntegerv(GL20.GL_DEPTH_BITS,depth);actualDepthBits=depth.get(0);
        Gdx.app.log("LongWayHome", "Depth bits="+actualDepthBits+", camera near=3 far=240");
        created=true;resize(Gdx.graphics.getWidth(),Gdx.graphics.getHeight());
        platform.report("3D journey ready");
    }
    private Model model(String shape,String color,boolean emissive){
        String key=shape+color+(emissive?"e":"");Model result=models.get(key);if(result!=null)return result;
        Color c=Color.valueOf(color);Material m=new Material(ColorAttribute.createDiffuse(c));
        if(emissive)m.set(ColorAttribute.createEmissive(new Color(c).mul(.72f)));
        else m.set(ColorAttribute.createSpecular(.09f,.10f,.10f,1),FloatAttribute.createShininess(28));
        float surface=shape.equals("asphalt")?ScenicShaderProvider.ASPHALT:shape.equals("grass")?ScenicShaderProvider.GRASS:
                shape.equals("paving")?ScenicShaderProvider.PAVEMENT:shape.equals("water")?ScenicShaderProvider.WATER:
                shape.equals("roof")?ScenicShaderProvider.ROOF:shape.equals("bark")?ScenicShaderProvider.BARK:
                shape.equals("wall")?ScenicShaderProvider.WALL:shape.equals("glass")?ScenicShaderProvider.GLASS:0;
        if(surface>0)m.set(new ScenicShaderProvider.SurfaceAttribute(surface));
        if(shape.equals("glass")){
            m.id="journey-window";
            m.set(ColorAttribute.createSpecular(.48f,.56f,.59f,1),FloatAttribute.createShininess(72));
            m.set(ColorAttribute.createEmissive(0,0,0,1));windowMaterials.add(m);
        }
        MeshBuilder geometry=new MeshBuilder();geometry.begin(ATTR,GL20.GL_TRIANGLES);
        if(shape.startsWith("crown")){
            int variant=shape.charAt(shape.length()-1)-'0';Matrix4 transform=new Matrix4();
            for(int k=0;k<9;k++){
                double angle=k*2.39996+variant*.71;
                float spread=k==0?0:.21f+(float)JourneySimulation.noise(variant*41+k*7)*.09f;
                float y=k==0?.12f:(float)JourneySimulation.noise(variant*61+k*13)*.52f-.25f;
                float size=.49f+(float)JourneySimulation.noise(variant*97+k*31)*.16f;
                transform.setToTranslation((float)Math.cos(angle)*spread,y,(float)Math.sin(angle)*spread)
                        .scale(size,size*(.83f+(float)JourneySimulation.noise(k+variant)*.4f),size);
                geometry.setVertexTransform(transform);geometry.sphere(1,1,1,8,6);
            }
            geometry.setVertexTransform(new Matrix4());
        }else if(shape.equals("spruce")){
            Matrix4 transform=new Matrix4();
            for(int k=0;k<6;k++){
                float width=1.08f-k*.145f;
                transform.setToTranslation(0,-.27f+k*.135f,0).rotate(Vector3.Y,k*19).scale(width,.43f,width);
                geometry.setVertexTransform(transform);geometry.cone(1,1,1,9);
            }
            geometry.setVertexTransform(new Matrix4());
        }else if(shape.equals("cylinder")||shape.equals("bark"))geometry.cylinder(1,1,1,10);
        else if(shape.equals("sphere"))geometry.sphere(1,1,1,10,7);
        else if(shape.equals("cone"))geometry.cone(1,1,1,10);
        else geometry.box(1,1,1);
        Mesh mesh=new Mesh(Mesh.VertexDataType.VertexBufferObjectSubData,true,geometry.getNumVertices(),geometry.getNumIndices(),geometry.getAttributes());geometry.end(mesh);
        builder.begin();builder.part("shape",mesh,GL20.GL_TRIANGLES,m);result=builder.end();models.put(key,result);return result;
    }
    private static final class ManagedMeshPool implements ModelCache.MeshPool {
        private final Array<Mesh> free=new Array<Mesh>(),used=new Array<Mesh>();
        @Override public Mesh obtain(VertexAttributes attributes,int vertexCount,int indexCount){
            for(int i=0;i<free.size;i++){Mesh mesh=free.get(i);if(mesh.getVertexAttributes().equals(attributes)&&mesh.getMaxVertices()>=vertexCount&&mesh.getMaxIndices()>=indexCount){free.removeIndex(i);used.add(mesh);return mesh;}}
            // Retire one undersized buffer of the same layout instead of retaining each historical size.
            for(int i=0;i<free.size;i++)if(free.get(i).getVertexAttributes().equals(attributes)){free.removeIndex(i).dispose();break;}
            int vertices=capacity(vertexCount),indices=capacity(indexCount);
            Mesh mesh=new Mesh(Mesh.VertexDataType.VertexBufferObjectSubData,true,vertices,indices,attributes);used.add(mesh);return mesh;
        }
        private static int capacity(int value){int n=256;while(n<value)n<<=1;return n;}
        @Override public void flush(){free.addAll(used);used.clear();}
        @Override public void dispose(){for(Mesh mesh:free)mesh.dispose();for(Mesh mesh:used)mesh.dispose();free.clear();used.clear();}
    }
    private ModelInstance instance(String shape,String color,boolean emit,boolean dynamic){String key=shape+color+(emit?"e":"");Model mod=model(shape,color,emit);if(!dynamic)return new ModelInstance(mod);Array<ModelInstance> list=pools.get(key);if(list==null){list=new Array<ModelInstance>();pools.put(key,list);}Integer n=poolUsed.get(key);int i=n==null?0:n;if(i>=list.size)list.add(new ModelInstance(mod));poolUsed.put(key,i+1);return list.get(i);}
    private ModelInstance put(Array<ModelInstance> target,boolean dynamic,String shape,String color,float x,float y,float z,float w,float h,float d,float yaw,float roll,boolean emit){ModelInstance i=instance(shape,color,emit,dynamic);i.transform.setToTranslation(x,y,z).rotate(Vector3.Y,yaw).rotate(Vector3.Z,roll).scale(w,h,d);target.add(i);return i;}
    private void box(String color,float x,float y,float z,float w,float h,float d){put(world,false,"box",color,x,y,z,w,h,d,0,0,false);}
    private void surfaceBox(String shape,String color,float x,float y,float z,float w,float h,float d){put(world,false,shape,color,x,y,z,w,h,d,0,0,false);}
    private void segment(Array<ModelInstance> target,boolean dynamic,String shape,String color,float ax,float ay,float az,float bx,float by,float bz,float width){
        segmentA.set(ax,ay,az);segmentB.set(bx,by,bz);segmentDirection.set(segmentB).sub(segmentA);
        float length=segmentDirection.len();if(length<.0001f)return;
        segmentRotation.setFromCross(Vector3.Y,segmentDirection.scl(1/length));
        ModelInstance instance=instance(shape,color,false,dynamic);
        instance.transform.setToTranslation((ax+bx)*.5f,(ay+by)*.5f,(az+bz)*.5f).rotate(segmentRotation).scale(width,length,width);target.add(instance);
    }
    private void tree(float x,float z,float scale,boolean pine,long seed){
        float height=(pine?3.7f:2.9f)*scale;
        put(world,false,"bark","74634d",x,height*.5f,z,.30f*scale,height,.30f*scale,0,0,false);
        if(!pine)for(int k=0;k<3;k++){
            double a=k*2.1+JourneySimulation.noise(seed+13)*3;
            segment(world,false,"bark","7e6c50",x,height*.62f,z,x+(float)Math.cos(a)*.9f*scale,height+.7f*scale,z+(float)Math.sin(a)*.9f*scale,.13f*scale);
        }
        String color=LEAVES[Math.floorMod((int)(seed^(seed>>>32)),LEAVES.length)];
        if(Math.abs(x)<31)buildingTrees.add(new TreeVisual(x,z,scale,pine,seed,color));
        else put(world,false,pine?"spruce":"crown"+Math.floorMod(seed,4),color,x,(pine?4.1f:3.7f)*scale,z,
                (pine?3.7f:4.9f)*scale,(pine?6.0f:4.2f)*scale,(pine?3.7f:4.6f)*scale,(float)(seed%360),0,false);
    }
    private void shrub(float x,float z,float size,long seed){
        put(world,false,"crown"+Math.floorMod(seed,4),LEAVES[Math.floorMod((int)seed,LEAVES.length)],x,.55f*size,z,1.6f*size,1.3f*size,1.5f*size,(float)(seed%360),0,false);
    }
    private void bench(float x,float z,float yaw){
        for(int j=0;j<4;j++)put(world,false,"box","9d8260",x,.62f,z+(j-1.5f)*.12f,1.8f,.11f,.095f,yaw,0,false);
        for(int side:new int[]{-1,1})box("455a56",x+side*.65f,.31f,z,.09f,.62f,.45f);
        box("9d8260",x,1.03f,z+.27f,1.8f,.54f,.10f);
    }
    private void planter(float x,float z,long seed){
        box("aba18a",x,.35f,z,1.7f,.7f,1.1f);box("685e4b",x,.72f,z,1.5f,.05f,.9f);shrub(x,z,.8f,seed);
        for(int k=0;k<3;k++)put(world,false,"sphere",k%2==0?"cd9a76":"d6bf81",x+(k-1)*.38f,1.1f,z-.15f,.17f,.18f,.16f,0,0,false);
    }
    private void house(float x,float z,float w,float h,float d,int variant){
        String[] walls={simulation.profile().wallColor,"bcc4bc","dbd3bc","bec5bd","c7a994","cbd0c3"};
        String wall=walls[Math.floorMod(variant,walls.length)];boolean shop=Math.floorMod(variant,5)==0;
        surfaceBox("wall",wall,x,h*.5f,z,w,h,d);box("9c9b8b",x,.19f,z,w+.24f,.38f,d+.24f);
        if(shop){
            surfaceBox("roof","687b7a",x,h+.16f,z,w+.45f,.3f,d+.45f);
            box(wall,x,h+.48f,z-d*.5f,w+.25f,.6f,.22f);
            box("58716b",x,2.95f,z-d*.5f-.10f,w*.83f,.65f,.18f);
            for(int k=-2;k<=2;k++)box("d9d4b9",x+k*w*.115f,2.97f,z-d*.5f-.21f,w*.06f,.26f,.025f);
        }else{
            float ridge=h+1.35f;
            String roof=variant%3==0?"697c7b":variant%3==1?simulation.profile().roofColor:"886957";
            put(world,false,"roof",roof,x-w*.25f,ridge-.6f,z,w*.62f,.25f,d+.65f,0,31,false);
            put(world,false,"roof",roof,x+w*.25f,ridge-.6f,z,w*.62f,.25f,d+.65f,0,-31,false);
            box("b0a48a",x+w*.25f,h+1.6f,z+d*.23f,.5f,1.8f,.62f);
            box("756b5a",x+w*.25f,h+2.53f,z+d*.23f,.64f,.12f,.72f);
        }
        for(int row=0;row<(h>6?2:1);row++)for(int q=-1;q<=1;q++){
            float wy=shop&&row==0?1.65f:2.7f+row*2.3f,wx=x+q*w*.27f;
            float ww=shop&&row==0?1.55f:1.02f,hh=shop&&row==0?1.9f:1.32f;
            box("e1ddc9",wx,wy,z-d*.5f-.08f,ww+.17f,hh+.18f,.16f);
            put(world,false,"glass",GLASS,wx,wy,z-d*.5f-.18f,ww,hh,.07f,0,0,false);
            box(CREAM,wx,wy,z-d*.5f-.23f,.065f,hh,.035f);
            box(CREAM,wx,wy,z-d*.5f-.23f,ww,.065f,.035f);
            box("b5b2a0",wx,wy-hh*.5f-.1f,z-d*.5f-.25f,ww+.3f,.12f,.27f);
        }
        for(int side:new int[]{-1,1})for(int q=-1;q<=1;q++){
            float wz=z+q*d*.28f;box("dfdcc7",x+side*(w*.5f+.07f),2.8f,wz,.15f,1.45f,1.12f);
            put(world,false,"glass",GLASS,x+side*(w*.5f+.16f),2.8f,wz,.07f,1.2f,.9f,0,0,false);
            box(CREAM,x+side*(w*.5f+.21f),2.8f,wz,.035f,1.2f,.065f);
        }
        box("e1dbc6",x,1.13f,z-d*.5f-.09f,1.43f,2.3f,.14f);
        box(variant%2==0?"4b665e":"78584b",x,1.06f,z-d*.5f-.18f,1.14f,2.12f,.13f);
        box("b7ae84",x+.37f,1.0f,z-d*.5f-.26f,.08f,.1f,.04f);
        box("a7a796",x,.12f,z-d*.5f-.6f,1.8f,.24f,.9f);
        if(shop||variant%3==0)for(int k=0;k<7;k++)put(world,false,"box",k%2==0?"e7dfc5":variant%2==0?"a86453":"547b70",x-w*.5f+(k+.5f)*w/7,2.65f,z-d*.5f-.85f,w/7,.15f,1.6f,0,-7,false);
        for(int side:new int[]{-1,1})box("737b70",x+side*(w*.5f+.12f),h*.5f,z+d*.46f,.10f,h,.10f);
        if(variant%2==0)planter(x+w*.38f,z-d*.5f-1.15f,variant+17);
    }
    private void lamp(float x,float z){box("526d65",x,3.5f,z,.14f,7,.14f);box("526d65",x-.5f,6.85f,z,1.1f,.12f,.12f);put(world,false,"sphere","f1d49b",x-.9f,6.65f,z,.45f,.25f,.45f,0,0,true);buildingLamps.add(new Vector3(x-.9f,0.268f,z));}
    private void bridge(float z){surfaceBox("water","608b91",0,-.12f,z+54,900,.10f,60);box("aab6a3",0,-.4f,z+54,13.3f,.8f,61);for(int side:new int[]{-1,1}){box("d4d6bb",side*6.55f,1.35f,z+54,.2f,.18f,61);box("bdc8b3",side*6.55f,.65f,z+54,.15f,.13f,61);for(int k=0;k<16;k++)box("c4ccba",side*6.55f,.7f,z+25+k*4,.2f,1.5f,.22f);}for(int k=0;k<3;k++)box("96a695",0,-2,z+32+k*22,9,4,2);}
    private void tunnel(float z){box("96a883",-16,3,z+60,20,8,70);for(int k=0;k<8;k++){float zz=z+28+k*7;for(int seg=0;seg<9;seg++){double a=Math.PI*seg/8;float x=(float)Math.cos(a)*7.2f,y=2.5f+(float)Math.sin(a)*6.5f;/* Near half is cut away to keep the car visible. */if(x>3&&k>0&&k<7)continue;put(world,false,"box","a6b098",x,y,zz,2.9f,1,7.1f,0,(float)(a*180/Math.PI)-90,false);}put(world,false,"sphere","f4cf83",-5.8f,4.9f,zz,.4f,.25f,.35f,0,0,true);}box("758b7c",-6.8f,1.2f,z+52,1,2.5f,56);}
    private void station(float z){box("d0c4a3",22,.03f,z,29,.2f,30);box("e4d6b7",23,.16f,z,27,.12f,28);house(29,z+7,7,4.5f,7,1);for(float zz:new float[]{z-8,z+7})box("718575",24,2.9f,zz,.25f,5.8f,.25f);box("f1dfb5",29.7f,5.9f,z,3.3f,.35f,18);/* Near canopy edge is permanently cut away to keep the parked car visible. */box(RED,24.5f,5.6f,z-9,13.7f,.45f,.2f);box(RED,24.5f,5.6f,z+9,13.7f,.45f,.2f);for(float zz:new float[]{z-5,z+4}){box("be765e",18.2f,1.1f,zz,1,2.2f,.8f);box(CREAM,18.2f,2.2f,zz,1.1f,.15f,.9f);box(DARK,17.68f,1.65f,zz,.05f,.5f,.5f);put(world,false,"box","b8d59f",17.64f,1.68f,zz,.025f,.18f,.3f,0,0,true);}box("6f8071",11,4,z-11,.2f,8,.2f);box(RED,11,7.7f,z-11,3,2,.35f);box(CREAM,11,7.7f,z-11.2f,1.3f,1,.1f);box(RED,11,7.75f,z-11.28f,.7f,.5f,.04f);}
    /** Cache geometry in chunk-local coordinates; origin shifts never regenerate scenery. */
    private final class WorldTile implements RenderableProvider {
        final JourneySimulation.Chunk chunk;
        final ModelCache cache;
        final ArrayList<TreeVisual> trees;
        final ArrayList<Vector3> lamps;
        final Array<Material> windows = new Array<>();
        final Array<Renderable> cached = new Array<Renderable>();
        WorldTile(JourneySimulation.Chunk chunk) {
            this.chunk=chunk;trees=new ArrayList<>(buildingTrees);lamps=new ArrayList<>(buildingLamps);
            cache=new ModelCache(new ModelCache.Sorter(),new ManagedMeshPool());
            cache.begin();
            for(ModelInstance model:world)cache.add(model);
            cache.end();
            // ModelInstance copies its template material; update the references that
            // actually made it into this tile's cache, and release them with the tile.
            cache.getRenderables(cached,null);
            for(Renderable renderable:cached)if("journey-window".equals(renderable.material.id)
                    &&!windows.contains(renderable.material,true))windows.add(renderable.material);
            cached.clear();
        }
        @Override public void getRenderables(Array<Renderable> out,Pool<Renderable> pool) {
            // libGDX ModelCache returns its internal objects; copy before translating.
            cached.clear();cache.getRenderables(cached,pool);
            for(Renderable source:cached){Renderable copy=pool.obtain().set(source);copy.worldTransform.val[Matrix4.M23]+=(float)(chunk.start-origin);out.add(copy);}
            cached.clear();
        }
        void dispose(){cache.dispose();windows.clear();}
    }
    private boolean forecourtAt(double worldZ,double clearance){
        if(nearbyStations==null)return false;
        for(JourneySimulation.Station station:nearbyStations)if(Math.abs(worldZ-station.position)<clearance)return true;
        return false;
    }
    private boolean mainJunctionAt(JourneySimulation.Chunk chunk,double z){return chunk.terrain==JourneySimulation.Terrain.TOWN&&Math.abs(z-(chunk.stopLine()+10))<10;}
    private void houseFacing(float x,float z,float w,float h,float d,int variant,float yaw){
        int first=world.size;house(0,0,w,h,d,variant);
        Matrix4 transform=new Matrix4().setToTranslation(x,0,z).rotate(Vector3.Y,yaw);
        for(int i=first;i<world.size;i++)world.get(i).transform.mulLeft(transform);
    }
    private void curb(float x,float z,float length){
        box("b9baa9",x,.22f,z,.22f,.39f,length);
        for(float zz=z-length*.5f+2;zz<z+length*.5f;zz+=4)box("949e93",x,.42f,zz,.225f,.012f,.045f);
    }
    private void roadDrain(float x,float z){
        box("4e5c58",x,.178f,z,.48f,.025f,.9f);
        for(int k=0;k<4;k++)box("8e978a",x,.196f,z+(k-1.5f)*.19f,.43f,.018f,.06f);
    }
    private void roadsideBuildings(JourneySimulation.Chunk c,float length){
        for(int side:new int[]{-1,1})for(int j=0;j<length/18;j++){
            float z=j*18+9;double wz=c.start+z;
            double urban=simulation.settlementAt(wz);
            boolean clear=!mainJunctionAt(c,wz)&&Math.abs(wz-(c.stopLine()+10))>20;
            if(c.terrain!=JourneySimulation.Terrain.TOWN)clear=true;
            if(side>0&&forecourtAt(wz,31))clear=false;
            if(c.terrain==JourneySimulation.Terrain.BRIDGE&&z>13&&z<96)clear=false;
            if(c.terrain==JourneySimulation.Terrain.TUNNEL&&z>15&&z<101)clear=false;
            if(!clear||urban<.16)continue;
            long seed=c.seed+j*237L+side*79L;
            float row=16.8f+(float)(1-urban)*11;
            if(JourneySimulation.noise(seed+91)<urban*.91){
                float w=6.3f+(float)JourneySimulation.noise(seed+21)*3.2f;
                float d=6.7f+(float)JourneySimulation.noise(seed+34)*2.4f;
                float h=3.7f+(float)(urban*JourneySimulation.noise(seed+57)*4.0);
                houseFacing(side*row,z,w,h,d,(int)(seed%731),side>0?90:-90);
                float pathEnd=row-d*.5f;
                surfaceBox("paving","bcbca5",side*((9+pathEnd)*.5f),.07f,z,Math.max(.5f,pathEnd-9),.12f,1.6f);
                if(urban<.65){
                    for(int k=-1;k<=1;k++)shrub(side*(pathEnd+.5f),z+k*3.2f,.75f,seed+k*19);
                    box("a5a790",side*(row+1),.5f,z+w*.7f,10,.9f,.18f);
                }
            }else if(urban>.65){
                surfaceBox("paving","b5b9a3",side*14,.08f,z,8,.15f,12);
                bench(side*12,z-2,0);planter(side*17,z+3,seed);
                tree(side*17,z-3,.86f,false,seed+17);
            }
            if(j%2==0){
                tree(side*10.6f,z+5,.67f+(float)JourneySimulation.noise(seed)*.25f,false,seed+37);
                surfaceBox("grass","6b805d",side*10.6f,.01f,z+5,2.8f,.1f,2.8f);
            }
            if(j%2==1&&urban>.5){lamp(side*7.95f,z+4);roadDrain(side*5.83f,z-3);}
        }
    }
    private void townJunction(JourneySimulation.Chunk c,float length){
        float line=(float)(c.stopLine()-c.start),intersection=line+10;
        for(int side:new int[]{-1,1}){
            surfaceBox("paving","c5c4b0",side*7.6f,.12f,(intersection-6)*.5f,2.7f,.28f,intersection-6);
            surfaceBox("paving","c5c4b0",side*7.6f,.12f,(intersection+6+length)*.5f,2.7f,.28f,length-intersection-6);
            curb(side*6.18f,(intersection-6)*.5f,intersection-6);
            curb(side*6.18f,(intersection+6+length)*.5f,length-intersection-6);
            box("a5ac96",side*183,-.015f,intersection,354,.15f,14);
            surfaceBox("asphalt",simulation.profile().roadColor,side*183,.07f,intersection,354,.12f,12);
            box(CREAM,side*183,.19f,intersection-5.65f,354,.025f,.12f);
            box(CREAM,side*183,.19f,intersection+5.65f,354,.025f,.12f);
            for(int j=3;j<60;j++)box(CREAM,side*j*6,.19f,intersection,2.8f,.025f,.13f);
            box(CREAM,side*9,.19f,intersection-side*2.9f,.28f,.025f,5.6f);
            for(int bank:new int[]{-1,1}){
                surfaceBox("paving","c5c4b0",side*37,.12f,intersection+bank*7.6f,62,.28f,2.7f);
                for(int j=0;j<4;j++){
                    float x=side*(26+j*15);
                    if(bank<0&&j==0)continue;
                    house(x,intersection+bank*17,7.3f,4.2f+(j%2)*2.4f,7.8f,c.id*13+j+bank*7);
                    if(j%2==0)tree(x+side*5,intersection+bank*11,.72f,false,c.seed+j*31+bank);
                }
            }
        }
        box(CREAM,3,.19f,line,5.6f,.025f,.28f);box(CREAM,-3,.19f,intersection+10,5.6f,.025f,.28f);
        for(int j=-5;j<=5;j++){
            box(CREAM,j*1.05f,.19f,line+3,.6f,.025f,1.1f);
            box(CREAM,j*1.05f,.19f,intersection+7,.6f,.025f,1.1f);
        }
        // Tactile curb pads and pedestrian signal housings make the crossing readable.
        for(int side:new int[]{-1,1}){
            surfaceBox("paving","cebd83",side*6.8f,.278f,line+3,.9f,.025f,1.4f);
            box("405a54",side*7.0f,1.5f,line+4.4f,.10f,3,.10f);
            box("344d49",side*7.0f,2.7f,line+4.4f,.34f,.55f,.25f);
        }
    }
    private float riverCenter(JourneySimulation.Chunk c,double worldZ){
        // A common world-space curve meets exactly at chunk boundaries. At a district
        // edge the river bends away from the road, rather than ending in a square pool.
        double distance=100;
        if(c.id==0||simulation.chunkAt(c.start-.01).region!=JourneyDirector.Region.RIVERSIDE)
            distance=Math.min(distance,worldZ-c.start);
        if(simulation.chunkAt(c.end()+.01).region!=JourneyDirector.Region.RIVERSIDE)
            distance=Math.min(distance,c.end()-worldZ);
        double blend=Math.max(0,Math.min(1,distance/90));blend=blend*blend*(3-2*blend);
        return (float)(-28-3.2*Math.sin(worldZ*.017)-.9*Math.sin(worldZ*.005)-(1-blend)*110);
    }
    private float riverWidth(double worldZ){return 17.5f+(float)Math.sin(worldZ*.011)*1.5f;}
    private boolean clearOfRiver(JourneySimulation.Chunk c,float x,float z){
        return c.region!=JourneyDirector.Region.RIVERSIDE||Math.abs(x-riverCenter(c,c.start+z))>riverWidth(c.start+z)*.5f+2.5f;
    }
    private void riverside(JourneySimulation.Chunk c,float length){
        riverRibbon(c,length,true);riverRibbon(c,length,false);
        for(float z=0;z<length;z+=8){
            float span=Math.min(8,length-z),a=riverCenter(c,c.start+z),b=riverCenter(c,c.start+z+span);
            float x=(a+b)*.5f,mid=z+span*.5f,width=riverWidth(c.start+mid);
            if(z%24==0&&x>-70){
                shrub(x+width*.5f+2.2f,mid,.65f,c.seed+(long)z*23);
                put(world,false,"sphere","9a9c88",x-width*.5f-1.9f,.25f,mid+1,1.5f,.8f,1.1f,17,0,false);
            }
        }
    }
    private void riverRibbon(JourneySimulation.Chunk c,float length,boolean bank){
        // Shared endpoint edges make one continuous strip, including the bend away
        // from a district. Separate rotated rectangles would leave triangular gaps.
        MeshBuilder geometry=new MeshBuilder();geometry.begin(ATTR,GL20.GL_TRIANGLES);
        float y=bank?-.015f:.0125f;
        for(float z=0;z<length;z+=8){
            float end=Math.min(length,z+8),a=riverCenter(c,c.start+z),b=riverCenter(c,c.start+end);
            float aw=riverWidth(c.start+z)*.5f+(bank?1.5f:0),bw=riverWidth(c.start+end)*.5f+(bank?1.5f:0);
            geometry.rect(a-aw,y,z,b-bw,y,end,b+bw,y,end,a+aw,y,z,0,1,0);
        }
        Mesh mesh=new Mesh(Mesh.VertexDataType.VertexBufferObjectSubData,true,geometry.getNumVertices(),geometry.getNumIndices(),geometry.getAttributes());
        geometry.end(mesh);
        Material material=model(bank?"grass":"water",bank?"a5a889":"6d9496",false).materials.first();
        builder.begin();builder.part("river",mesh,GL20.GL_TRIANGLES,material);Model strip=builder.end();
        buildingModels.add(strip);world.add(new ModelInstance(strip));
    }
    private void ruralScenery(JourneySimulation.Chunk c,float length){
        for(int side:new int[]{-1,1})for(int j=0;j<length/14;j++){
            float z=j*14+7;double wz=c.start+z;
            if(side>0&&forecourtAt(wz,28))continue;
            if(c.terrain==JourneySimulation.Terrain.BRIDGE&&z>16&&z<92)continue;
            if(c.terrain==JourneySimulation.Terrain.TUNNEL&&side<0&&z>18&&z<100)continue;
            double urban=simulation.settlementAt(wz),woods=simulation.woodlandAt(wz);
            long seed=c.seed+j*31L+side*71;
            if(urban>.65)continue;
            if(JourneySimulation.noise(seed+7)<.52+woods*.45){
                float x=side*(13.6f+(float)JourneySimulation.noise(seed+11)*12);
                if(clearOfRiver(c,x,z))tree(x,z,.78f+(float)JourneySimulation.noise(seed+29)*.57f,
                        c.region==JourneyDirector.Region.HILLS||c.region==JourneyDirector.Region.WOODLAND&&j%3==0,seed);
            }
            if(woods>.42){
                float farX=side*(35+(float)JourneySimulation.noise(seed+41)*18);
                if(clearOfRiver(c,farX,z+4))tree(farX,z+4,1.3f+(float)JourneySimulation.noise(seed+61)*.7f,j%3==0,seed+93);
                if(JourneySimulation.noise(seed+159)<(woods-.42)*1.6){
                    float x=side*(23+(float)JourneySimulation.noise(seed+181)*7);
                    float zz=Math.min(length-.2f,z+6);
                    if(clearOfRiver(c,x,zz))tree(x,zz,1.03f+(float)JourneySimulation.noise(seed+211)*.58f,j%4==0,seed+227);
                }
                if(j%2==0)shrub(side*11.5f,z,.7f+(float)woods*.5f,seed+137);
            }
            if(urban<.3&&c.terrain==JourneySimulation.Terrain.COUNTRY&&c.region!=JourneyDirector.Region.HILLS&&c.region!=JourneyDirector.Region.WOODLAND){
                box("92886c",side*10.2f,.61f,z,.13f,1.25f,.13f);
                box("b7ad90",side*10.2f,.78f,z+5.8f,.10f,.11f,11.6f);
                box("a99e83",side*10.2f,.36f,z+5.8f,.09f,.09f,11.6f);
            }
        }
        if(c.region==JourneyDirector.Region.COUNTRY||c.region==JourneyDirector.Region.SUBURB){
            surfaceBox("grass","b1aa73",-41,-.01f,length*.38f,46,.075f,length*.63f);
            surfaceBox("grass","8a9b71",45,-.01f,length*.7f,43,.075f,length*.46f);
            for(int k=0;k<6;k++)shrub(-18,12+k*length*.14f,.9f,c.seed+k*13);
            if(c.region==JourneyDirector.Region.COUNTRY){
                house(-48,length*.33f,11,5.1f,15,(int)c.id+71);
                for(int k=0;k<3;k++)put(world,false,"cylinder","bbab78",-29-k*6,.9f,length*.61f+k*4,1.8f,2.3f,1.8f,0,90,false);
            }
        }
        if(c.region==JourneyDirector.Region.RIVERSIDE)riverside(c,length);
        if(c.region==JourneyDirector.Region.HILLS||c.region==JourneyDirector.Region.WOODLAND||c.terrain==JourneySimulation.Terrain.TUNNEL){
            for(int side:new int[]{-1,1})for(int j=0;j<4;j++){
                float z=20+j*length/4,height=(c.region==JourneyDirector.Region.HILLS?24:12)+(float)JourneySimulation.noise(c.seed+j*31)*17;
                put(world,false,"sphere",side<0?"718467":"7c8e70",side*(55+j*11),-4,z,58,height,72,0,0,false);
                if(c.region==JourneyDirector.Region.HILLS&&j%2==0)put(world,false,"sphere","8d9282",side*43,1,z+12,11,10,15,18,0,false);
            }
        }
    }
    private void buildChunk(JourneySimulation.Chunk c){
        world.clear();buildingTrees.clear();buildingLamps.clear();
        float length=(float)c.length,start=c.id==0?-320:0,end=length,middle=(start+end)*.5f;
        if(c.terrain==JourneySimulation.Terrain.BRIDGE){
            surfaceBox("grass",simulation.profile().grassColor,0,-.6f,(start+24)*.5f,900,1.1f,24-start);
            surfaceBox("grass",simulation.profile().grassColor,0,-.6f,(84+end)*.5f,900,1.1f,end-84);
            box("85907a",0,-3.2f,54,900,1,60);
            box("b7b18f",0,-.35f,24,900,.5f,3);box("b7b18f",0,-.35f,84,900,.5f,3);
        }else surfaceBox("grass",simulation.profile().grassColor,0,-.6f,middle,900,1.1f,end-start);
        box("a6a994",0,-.015f,middle,14,.15f,end-start);
        surfaceBox("asphalt",simulation.profile().roadColor,0,.07f,middle,12,.12f,end-start);
        if(c.terrain==JourneySimulation.Terrain.BRIDGE)bridge(0);
        if(c.terrain==JourneySimulation.Terrain.TUNNEL)tunnel(0);
        if(c.terrain==JourneySimulation.Terrain.TOWN)townJunction(c,length);
        else if(c.terrain==JourneySimulation.Terrain.COUNTRY){
            // Suburban footways taper with the settlement envelope, rather than swapping an entire slab.
            for(float z=0;z<length;z+=12){
                float span=Math.min(12,length-z);double density=simulation.settlementAt(c.start+z+span*.5f);
                if(density>.20){
                    float width=(float)Math.min(2.7,(density-.20)*11);
                    for(int side:new int[]{-1,1})if(side<0||!forecourtAt(c.start+z+span*.5f,25))
                        surfaceBox("paving","c5c4b0",side*(6.3f+width*.5f),.12f,z+span*.5f,width,.28f,span);
                }
            }
        }
        roadsideBuildings(c,length);ruralScenery(c,length);
        int first=(int)Math.ceil((c.start+start)/6);
        for(int j=first;j*6<c.end();j++)if(!mainJunctionAt(c,j*6))box(CREAM,0,.19f,(float)(j*6-c.start),.13f,.025f,2.8f);
        if(c.terrain==JourneySimulation.Terrain.TOWN){
            float center=(float)(c.stopLine()+10-c.start),a=center-6,b=center+6;
            for(int side:new int[]{-1,1}){
                box(CREAM,side*5.65f,.19f,(start+a)*.5f,.11f,.025f,a-start);
                box(CREAM,side*5.65f,.19f,(b+end)*.5f,.11f,.025f,end-b);
            }
        }else for(int side:new int[]{-1,1})box(CREAM,side*5.65f,.19f,middle,.11f,.025f,end-start);
        for(JourneySimulation.Station station:nearbyStations)if(station.chunkId==c.id)station((float)(station.position-c.start));
        tiles.put(c.id,new WorldTile(c));cacheBuilds++;world.clear();buildingTrees.clear();buildingLamps.clear();
        // ModelCache has copied the strip vertices into its own managed meshes.
        for(Model model:buildingModels)model.dispose();buildingModels.clear();
    }
    private void updateWorld(){
        double nextOrigin=Math.floor(simulation.position()/512)*512;
        if(nextOrigin!=origin){float delta=(float)(nextOrigin-origin);if(!firstCamera){camera.position.z-=delta;focus.z-=delta;}origin=nextOrigin;}
        nearbyStations=simulation.stationsNear(600,800);
        for(JourneySimulation.Chunk chunk:simulation.chunksNear(300,500))if(!tiles.containsKey(chunk.id))buildChunk(chunk);
        Iterator<WorldTile> iterator=tiles.values().iterator();
        while(iterator.hasNext()){WorldTile tile=iterator.next();if(tile.chunk.end()<simulation.position()-380||tile.chunk.start>simulation.position()+800){tile.dispose();iterator.remove();}}
        maxTiles=Math.max(maxTiles,tiles.size());
    }
    private void light(JourneySimulation.Chunk c,float x){float line=(float)(c.stopLine()-origin);put(moving,true,"box","47665f",x,3.5f,line,.16f,7,.16f,0,0,false);put(moving,true,"box",DARK,x,6,line,.66f,1.95f,.5f,0,0,false);JourneySimulation.Phase phase=simulation.phase(c);for(int k=0;k<3;k++){String col=k==0?(phase==JourneySimulation.Phase.RED?"f07b57":"604c45"):k==1?(phase==JourneySimulation.Phase.AMBER?"f4cf72":"686049"):(phase==JourneySimulation.Phase.GREEN?"a4d7a3":"42635b");put(moving,true,"sphere",col,x,6.6f-k*.59f,line-.28f,.39f,.39f,.12f,0,0,true);}}
    private void hose(){if(simulation.service()!=JourneySimulation.Service.REFUELLING||simulation.battery()>=100)return;float z=(float)(simulation.position()-origin);Vector3[] p={new Vector3(17.7f,1.6f,z+4),new Vector3(17.2f,.65f,z+3.4f),new Vector3(16.3f,.5f,z+2),new Vector3(16.45f,1.1f,z-1.1f)};for(int i=0;i<p.length-1;i++){Vector3 v=new Vector3(p[i+1]).sub(p[i]);float len=v.len();Quaternion q=new Quaternion().setFromCross(Vector3.Y,v.nor());ModelInstance m=instance("cylinder",DARK,false,true);m.transform.setToTranslation(new Vector3(p[i]).add(p[i+1]).scl(.5f)).rotate(q).scale(.12f,len,.12f);moving.add(m);}}
    private void swayingTrees(){
        visibleTrees=0;
        double time=simulation.time();
        for(WorldTile tile:tiles.values())for(TreeVisual tree:tile.trees){
            float z=(float)(tile.chunk.start+tree.z-origin),scale=tree.scale;
            cullCenter.set(tree.x,3.8f*scale,z);
            if(!camera.frustum.sphereInFrustum(cullCenter,6.5f*scale))continue;
            double phase=JourneySimulation.noise(tree.seed+49)*Math.PI*2;
            float bend=(float)(Math.sin(time*.79+phase)+.38*Math.sin(time*1.37+phase*.73))*(1.35f+wetness*1.1f);
            float lean=(float)Math.sin(time*.43+phase*1.6)*(.6f+wetness*.35f);
            ModelInstance crown=instance(tree.pine?"spruce":"crown"+Math.floorMod(tree.seed,4),tree.color,false,true);
            crown.transform.setToTranslation(tree.x,2.1f*scale,z).rotate(Vector3.Z,bend).rotate(Vector3.X,lean)
                    .translate(0,(tree.pine?2.0f:1.6f)*scale,0).rotate(Vector3.Y,(float)(tree.seed%360))
                    .scale((tree.pine?3.7f:4.9f)*scale,(tree.pine?6.0f:4.2f)*scale,(tree.pine?3.7f:4.6f)*scale);
            moving.add(crown);visibleTrees++;
        }
    }
    private float hx(float x,float z){return humanX+(x*humanCos+z*humanSin)*humanScale;}
    private float hz(float x,float z){return humanZ+(z*humanCos-x*humanSin)*humanScale;}
    private void humanPart(String shape,String color,float x,float y,float z,float w,float h,float d){
        put(moving,true,shape,color,hx(x,z),humanBase+y*humanScale,hz(x,z),w*humanScale,h*humanScale,d*humanScale,humanYaw,0,false);
    }
    private void humanLimb(String color,float ax,float ay,float az,float bx,float by,float bz,float width){
        segment(moving,true,"cylinder",color,hx(ax,az),humanBase+ay*humanScale,hz(ax,az),hx(bx,bz),humanBase+by*humanScale,hz(bx,bz),width*humanScale);
    }
    private void pedestrians(){
        visiblePeople=0;
        for(StreetLifeSimulation.Person person:simulation.pedestrians()){
            humanX=(float)person.x;humanZ=(float)(person.z-origin);
            cullCenter.set(humanX,1,humanZ);if(!camera.frustum.sphereInFrustum(cullCenter,2.3f))continue;
            humanYaw=(float)person.heading;double radians=Math.toRadians(person.heading);
            humanSin=(float)Math.sin(radians);humanCos=(float)Math.cos(radians);
            humanScale=.94f+(float)JourneySimulation.noise(person.id*23+7)*.13f;
            humanBase=Math.abs(person.x)<6.1?.16f:.28f;
            float motion=(float)Math.min(1,person.speed/1.2),phase=(float)person.walkingPhase;
            float bob=(float)Math.cos(phase*2)*.012f*motion;
            String skin=SKINS[Math.floorMod((int)person.id*17,SKINS.length)];
            String shirt=SHIRTS[Math.floorMod(person.style,SHIRTS.length)],pants=TROUSERS[Math.floorMod(person.style,TROUSERS.length)];
            humanPart("box",shirt,0,1.18f+bob,0,.44f,.52f,.27f);
            humanPart("sphere",shirt,0,1.39f+bob,0,.50f,.18f,.29f);
            humanPart("box",pants,0,.89f+bob,0,.35f,.19f,.25f);
            humanPart("cylinder",skin,0,1.51f+bob,0,.12f,.15f,.12f);
            humanPart("sphere",skin,0,1.67f+bob,.01f,.28f,.33f,.28f);
            humanPart("sphere",person.style%3==0?"766c52":"493f35",0,1.79f+bob,-.025f,.285f,.14f,.28f);
            for(int side:new int[]{-1,1}){
                float stride=(float)Math.sin(phase+(side>0?Math.PI:0))*motion;
                float lift=Math.max(0,(float)Math.cos(phase+(side>0?Math.PI:0)))*.10f*motion;
                humanLimb(pants,side*.105f,.91f+bob,0,side*.12f,.53f,stride*.18f,.14f);
                humanLimb(pants,side*.12f,.53f,stride*.18f,side*.12f,.13f+lift,stride*.31f,.115f);
                humanPart("box","3f453f",side*.12f,.085f+lift,stride*.31f+.065f,.15f,.13f,.29f);
                humanLimb(shirt,side*.255f,1.39f+bob,0,side*.29f,1.13f,-stride*.13f,.125f);
                humanLimb(skin,side*.29f,1.13f,-stride*.13f,side*.27f,.94f,-stride*.24f,.09f);
                humanPart("sphere",skin,side*.27f,.91f,-stride*.24f,.11f,.14f,.10f);
                if(side>0&&person.style%4==1)humanPart("box","a49371",.30f,.72f,-stride*.24f,.17f,.28f,.24f);
            }
            visiblePeople++;
            decal(contactShadows, "cshadow", contactShadowModel, humanX, humanBase + 0.018f, humanZ,
                    0.95f * humanScale, 0.95f * humanScale, humanYaw, 0.42f * (1f - night * 0.45f));
        }
    }
    private static final class RadialTextureData implements TextureData {
        private final int size;
        private final boolean glow;
        RadialTextureData(int size, boolean glow) { this.size = size; this.glow = glow; }
        @Override public TextureDataType getType() { return TextureDataType.Pixmap; }
        @Override public boolean isPrepared() { return true; }
        @Override public void prepare() {}
        @Override public Pixmap consumePixmap() {
            Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
            float half = (size - 1) * 0.5f;
            for (int y = 0; y < size; y++) {
                float dy = (y - half) / half;
                for (int x = 0; x < size; x++) {
                    float dx = (x - half) / half;
                    float r = (float)Math.sqrt(dx * dx + dy * dy);
                    float falloff = Math.max(0f, 1f - r);
                    float alpha = glow ? falloff * falloff * (1f + 0.35f * falloff) : falloff * falloff;
                    alpha = Math.min(1f, alpha);
                    if (glow) pixmap.setColor(1f, 1f, 1f, alpha);
                    else pixmap.setColor(0.03f, 0.04f, 0.06f, alpha);
                    pixmap.drawPixel(x, y);
                }
            }
            return pixmap;
        }
        @Override public boolean disposePixmap() { return true; }
        @Override public void consumeCustomData(int target) { throw new UnsupportedOperationException(); }
        @Override public int getWidth() { return size; }
        @Override public int getHeight() { return size; }
        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }
        @Override public boolean useMipMaps() { return true; }
        @Override public boolean isManaged() { return true; }
    }
    private Model buildDecalModel(Texture texture, float r, float g, float b, boolean additive) {
        Material mat = new Material(
                TextureAttribute.createDiffuse(texture),
                ColorAttribute.createDiffuse(r, g, b, 1f),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, additive ? GL20.GL_ONE : GL20.GL_ONE_MINUS_SRC_ALPHA, 1f),
                new DepthTestAttribute(GL20.GL_LEQUAL, false));
        MeshBuilder mb = new MeshBuilder();
        mb.begin(VertexAttributes.Usage.Position | VertexAttributes.Usage.TextureCoordinates, GL20.GL_TRIANGLES);
        mb.rect(-0.5f, 0f, 0.5f, 0.5f, 0f, 0.5f, 0.5f, 0f, -0.5f, -0.5f, 0f, -0.5f, 0f, 1f, 0f);
        Mesh mesh = new Mesh(Mesh.VertexDataType.VertexBufferObjectSubData, true, mb.getNumVertices(), mb.getNumIndices(), mb.getAttributes());
        mb.end(mesh);
        builder.begin();
        builder.part("decal", mesh, GL20.GL_TRIANGLES, mat);
        return builder.end();
    }
    private void decal(Array<ModelInstance> target, String key, Model mod,
                       float x, float y, float z, float w, float d, float yaw, float opacity) {
        if (mod == null || opacity <= 0.005f) return;
        Array<ModelInstance> list = pools.get(key);
        if (list == null) { list = new Array<ModelInstance>(); pools.put(key, list); }
        Integer n = poolUsed.get(key);
        int i = n == null ? 0 : n;
        if (i >= list.size) list.add(new ModelInstance(mod));
        poolUsed.put(key, i + 1);
        ModelInstance inst = list.get(i);
        inst.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw).scale(w, 1f, d);
        BlendingAttribute blend = (BlendingAttribute)inst.materials.first().get(BlendingAttribute.Type);
        if (blend != null) blend.opacity = opacity;
        target.add(inst);
    }
    private void addVehicleDecals(float x, float z, float yaw, boolean braking, boolean hero) {
        float shadowY = Math.abs(x) > 9f ? 0.226f : 0.148f;
        decal(contactShadows, "cshadow", contactShadowModel, x, shadowY, z,
                2.65f, 5.1f, yaw, 0.56f * (1f - night * 0.40f));
        if (night <= 0.04f && !braking) return;
        double rad = Math.toRadians(yaw);
        float fx = (float)Math.sin(rad), fz = (float)Math.cos(rad);
        float lightY = Math.abs(x) > 9f ? 0.228f : 0.208f;
        if (night > 0.04f) {
            float ahead = hero ? 5.2f : 4.1f;
            float beamW = hero ? 3.2f : 2.5f;
            float beamD = hero ? 8.8f : 6.0f;
            decal(lightPools, "hpool", headlightPoolModel, x + fx * ahead, lightY, z + fz * ahead,
                    beamW, beamD, yaw, night * (hero ? 0.30f : 0.18f));
        }
        float brakeAlpha = (braking ? 0.34f : 0.14f) * (0.25f + 0.75f * night);
        if (brakeAlpha > 0.02f) {
            decal(lightPools, "bpool", brakePoolModel, x - fx * 2.8f, lightY - 0.002f, z - fz * 2.8f,
                    2.4f, 2.8f, yaw, brakeAlpha);
        }
    }
    private void movingWorld(){
        moving.clear();rain.clear();contactShadows.clear();lightPools.clear();poolUsed.clear();vehicles.beginFrame();
        swayingTrees();pedestrians();
        float z=(float)(simulation.position()-origin);
        float heroX=(float)simulation.lateral(), heroYaw=(float)simulation.heading();
        boolean heroBraking=simulation.acceleration()<-.1||simulation.waiting();
        moving.add(vehicles.pose(-1,snapshot.carModel,heroX,z,heroYaw,
                simulation.position(),(float)simulation.speed(),(float)simulation.wheelSteering(),
                heroBraking,night,true));
        addVehicleDecals(heroX,z,heroYaw,heroBraking,true);
        for(JourneySimulation.Chunk chunk:simulation.chunksNear(240,320))if(chunk.terrain==JourneySimulation.Terrain.TOWN){light(chunk,-6.5f);light(chunk,6.5f);}
        for(TrafficSimulation.Vehicle car:simulation.traffic()){
            float localZ=(float)(car.z-origin);
            boolean carBraking=car.speed<.1;
            ModelInstance visual=vehicles.pose(car.id,car.modelIndex,(float)car.x,localZ,(float)car.yaw,car.distance,(float)car.speed,0,carBraking,night,false);
            cullCenter.set((float)car.x,1.5f,localZ);
            if(camera.frustum.sphereInFrustum(cullCenter,4)){
                moving.add(visual);
                addVehicleDecals((float)car.x,localZ,(float)car.yaw,carBraking,false);
            }
        }
        if(night>0.04f){
            for(WorldTile tile:tiles.values())for(Vector3 lamp:tile.lamps){
                float lz=(float)(tile.chunk.start+lamp.z-origin);
                cullCenter.set(lamp.x,0.5f,lz);
                if(camera.frustum.sphereInFrustum(cullCenter,5f)){
                    decal(lightPools,"lpool",lampPoolModel,lamp.x,lamp.y,lz,7.5f,7.5f,0f,night*0.36f);
                }
            }
        }
        vehicles.endFrame();hose();
        if(snapshot.mediaActive){for(int i=0;i<2;i++){float h=(float)((simulation.time()*.6+i*.8)%1.8);float x=(float)simulation.lateral()+1.6f+i*.5f;put(moving,true,"sphere","f0d48e",x,3+h,z-.5f,.26f,.16f,.2f,0,0,true);put(moving,true,"box","f0d48e",x+.1f,3.35f+h,z-.5f,.06f,.65f,.06f,0,0,true);}}
        if(snapshot.weatherMode==2){for(int i=0;i<65;i++){float x=(float)(JourneySimulation.noise(i*17+23)*55-25);float zz=z+(float)(JourneySimulation.noise(i*37+11)*75-20);float y=1+(float)((JourneySimulation.noise(i*11)*20-simulation.time()*11)%20+20)%20;put(rain,true,"cylinder","b2c6bd",x,y,zz,.025f,.9f,.025f,0,-10,false);}}
    }
    private void lighting(float dt){
        float targetWet=snapshot.weatherMode==2?1:0;
        wetness=snapshot.paused?targetWet:wetness+(targetWet-wetness)*(1-(float)Math.exp(-dt*.4f));
        float hour=snapshot.timeHours;
        night=Math.max(0,Math.min(1,(Math.abs(hour-12)-5)/2));
        float cloudy=snapshot.weatherMode==0?0:snapshot.weatherMode==1?.11f:.20f;
        float golden=Math.max(0,1-Math.abs(Math.abs(hour-12)-5)/1.6f)*(1-night*.55f);
        ambient.set(.44f-cloudy*.50f,.49f-cloudy*.50f,.52f-cloudy*.42f,1).lerp(.46f,.36f,.30f,1,golden*.40f).lerp(.12f,.17f,.26f,1,night);
        ((ColorAttribute)environment.get(ColorAttribute.AmbientLight)).color.set(ambient);
        sun.color.set(.80f-cloudy,.74f-cloudy,.62f-cloudy,1).lerp(1.0f,.60f,.30f,1,golden*.72f).lerp(.18f,.25f,.39f,1,night);
        double angle=Math.PI*(hour-6)/12;
        sun.direction.set((float)(-Math.cos(angle)*.75),-(.42f+(float)Math.max(0,Math.sin(angle))*.58f),-.34f).nor();
        sky.set(.73f,.82f,.85f,1).lerp(.88f,.67f,.48f,1,golden*.60f).lerp(.055f,.095f,.17f,1,night);
        if(cloudy>0)sky.lerp(.53f,.62f,.66f,1,cloudy*1.8f);
        groundBounce.set(.32f,.31f,.27f,1).lerp(.44f,.29f,.19f,1,golden*.55f).lerp(.06f,.08f,.13f,1,night);
        if(cloudy>0)groundBounce.lerp(.26f,.28f,.29f,1,cloudy);
        ColorAttribute fog=(ColorAttribute)environment.get(ColorAttribute.Fog);
        if(fog==null)environment.set(new ColorAttribute(ColorAttribute.Fog,sky));else fog.color.set(sky);
        illuminateWindows(windowMaterials);
        for(WorldTile tile:tiles.values())illuminateWindows(tile.windows);
        headlight.position.set((float)simulation.lateral(),1.1f,(float)(simulation.position()-origin)+5);headlight.intensity=night*12;
        scenicShaders.setScene(simulation.time(),origin,wetness);
        scenicShaders.setAtmosphere(camera.position,sky,groundBounce,sun.direction,night,golden);
    }
    private void illuminateWindows(Array<Material> windows){
        for(Material window:windows){ColorAttribute emission=(ColorAttribute)window.get(ColorAttribute.Emissive);emission.color.set(.29f*night,.22f*night,.105f*night,1);}
    }
    private void updateCamera(float dt){
        boolean portrait=camera.viewportWidth<camera.viewportHeight;
        float factor=snapshot.cinematic?(float)simulation.zoom():1;
        float z=(float)(simulation.position()-origin);
        float targetX=(float)simulation.lateral()+(simulation.service()==JourneySimulation.Service.REFUELLING?2:0);
        float look=simulation.service()==JourneySimulation.Service.REFUELLING?3:simulation.waiting()?7:10;
        focusTarget.set(targetX,1.25f,z+look);
        cameraTarget.set(targetX+(portrait?23:29)/factor,(portrait?32:28)/factor,z-(portrait?37:32)/factor);
        if(firstCamera||snapshot.paused){camera.position.set(cameraTarget);focus.set(focusTarget);firstCamera=false;}
        else{float blend=1-(float)Math.exp(-dt*2.6f);camera.position.lerp(cameraTarget,blend);focus.lerp(focusTarget,blend);}
        camera.up.set(Vector3.Y);camera.lookAt(focus);camera.update();
    }
    private float frameDelta(boolean android){
        if(!android)return Math.min(Gdx.graphics.getDeltaTime(),.1f);
        long now=System.nanoTime();
        if(lastAndroidFrameNanos!=0){long remaining=33333333L-(now-lastAndroidFrameNanos);if(remaining>0){try{Thread.sleep(remaining/1000000L,(int)(remaining%1000000L));}catch(InterruptedException e){Thread.currentThread().interrupt();}now=System.nanoTime();}}
        float dt=lastAndroidFrameNanos==0?1f/30f:Math.min((now-lastAndroidFrameNanos)*.000000001f,.1f);lastAndroidFrameNanos=now;return dt;
    }
    @Override public void render(){
        if(!created||disposed)return;
        boolean android=Gdx.app.getType()==ApplicationType.Android;
        snapshot=platform.snapshot();
        if(android&&!snapshot.paused)Gdx.graphics.setContinuousRendering(true);
        float dt=frameDelta(android);
        if(!snapshot.paused)simulation.advance(dt,snapshot.charging,snapshot.batteryPercent);
        updateWorld();lighting(dt);updateCamera(dt);
        scenicShaders.setAtmosphere(camera.position,sky,groundBounce,sun.direction,night,Math.max(0f,1f-Math.abs(Math.abs(snapshot.timeHours-12f)-5f)/1.6f)*(1f-night*.55f));
        movingWorld();
        if(shadow!=null){
            shadowCenter.set((float)simulation.lateral(),0,(float)(simulation.position()-origin)+12);
            shadow.begin(shadowCenter,Vector3.Z);Gdx.gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL);Gdx.gl.glPolygonOffset(1.5f,4f);
            depthBatch.begin(shadow.getCamera());
            for(WorldTile tile:tiles.values())if(tile.chunk.end()>simulation.position()-90&&tile.chunk.start<simulation.position()+115)depthBatch.render(tile);
            depthBatch.render(moving);depthBatch.end();Gdx.gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL);shadow.end();
        }
        Gdx.gl.glViewport(0,0,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());Gdx.gl.glClearColor(sky.r,sky.g,sky.b,1);Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT|GL20.GL_DEPTH_BUFFER_BIT);
        batch.begin(camera);
        for(WorldTile tile:tiles.values())if(tile.chunk.end()>simulation.position()-250&&tile.chunk.start<simulation.position()+320)batch.render(tile,environment);
        batch.render(moving,environment);if(rain.size>0)batch.render(rain,environment);
        if(contactShadows.size>0)batch.render(contactShadows);
        if(lightPools.size>0)batch.render(lightPools);
        batch.end();
        saveClock+=dt;statusClock+=dt;if(saveClock>=5)checkpoint();if(statusClock>=1){platform.report(simulation.status());statusClock=0;}
        if(android&&snapshot.paused){checkpoint();Gdx.graphics.setContinuousRendering(false);lastAndroidFrameNanos=0;}
    }
    /** Deterministic renderer diagnostics used by the offscreen verification harness. */
    public String diagnostics(){return "{\"depthBits\":"+actualDepthBits+",\"loadedChunks\":"+tiles.size()+",\"maxLoadedChunks\":"+maxTiles+",\"chunkBuilds\":"+cacheBuilds+",\"trafficActors\":"+simulation.traffic().size()+",\"pedestrianActors\":"+simulation.pedestrians().size()+",\"visiblePeople\":"+visiblePeople+",\"animatedTrees\":"+visibleTrees+",\"region\":\""+simulation.chunkAt(simulation.position()).region+"\",\"carModel\":"+snapshot.carModel+"}";}

    @Override public void resize(int width,int height){
        if(camera==null)return;camera.viewportWidth=Math.max(1,width);camera.viewportHeight=Math.max(1,height);
        float aspect=camera.viewportWidth/camera.viewportHeight;
        camera.fieldOfView=aspect>1?(float)Math.toDegrees(2*Math.atan(Math.tan(Math.toRadians(31))/aspect)):44;
        camera.update();
    }
    @Override public void pause(){lastAndroidFrameNanos=0;if(created&&!disposed)checkpoint();}
    @Override public void resume(){lastAndroidFrameNanos=0;}
    @Override public void dispose(){
        if(disposed)return;disposed=true;if(created)checkpoint();
        if(batch!=null)batch.dispose();if(depthBatch!=null)depthBatch.dispose();if(shadow!=null)shadow.dispose();
        for(WorldTile tile:tiles.values())tile.dispose();tiles.clear();
        if(vehicles!=null)vehicles.dispose();
        if(contactShadowModel!=null)contactShadowModel.dispose();
        if(lampPoolModel!=null)lampPoolModel.dispose();
        if(headlightPoolModel!=null)headlightPoolModel.dispose();
        if(brakePoolModel!=null)brakePoolModel.dispose();
        if(shadowBlobTexture!=null)shadowBlobTexture.dispose();
        if(lightPoolTexture!=null)lightPoolTexture.dispose();
        for(Model model:buildingModels)model.dispose();buildingModels.clear();
        for(Map.Entry<String,Model> entry:models.entrySet())entry.getValue().dispose();models.clear();windowMaterials.clear();buildingTrees.clear();buildingLamps.clear();
    }
}
