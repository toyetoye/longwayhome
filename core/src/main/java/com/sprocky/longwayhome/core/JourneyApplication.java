package com.sprocky.longwayhome.core;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.TextureData.TextureDataType;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelCache;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.RenderableProvider;
import com.badlogic.gdx.graphics.g3d.ModelCache.MeshPool;
import com.badlogic.gdx.graphics.g3d.ModelCache.Sorter;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalShadowLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.utils.MeshBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder.VertexInfo;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.Pool;
import com.badlogic.gdx.utils.Array.ArrayIterator;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class JourneyApplication extends ApplicationAdapter implements PresentationEvents.Receiver {
   private final JourneyPlatform platform;
   private final JourneySimulation simulation;
   private final CameraDirector cameraDirector = new CameraDirector();
   private volatile PresentationEvents.State presentationState = PresentationEvents.State.DEFAULT;
   private CityKit kit;
   private HomeApartment.AnchorSpec homeAnchor;
   private HomeApartment.WindowState homeWindowState;
   private final HashMap<String, Model> models = new HashMap<>();
   private final HashMap<String, Array<ModelInstance>> pools = new HashMap<>();
   private final HashMap<String, Integer> poolUsed = new HashMap<>();
   private final Array<ModelInstance> world = new Array();
   private final Array<ModelInstance> moving = new Array();
   private final Array<ModelInstance> rain = new Array();
   private final ModelBuilder builder = new ModelBuilder();
   private final Vector3 focus = new Vector3();
   private final Vector3 focusTarget = new Vector3();
   private final Vector3 cameraTarget = new Vector3();
   private final Vector3 shadowCenter = new Vector3();
   private final Vector3 cullCenter = new Vector3();
   private final Color sky = new Color();
   private final Color ambient = new Color();
   private final Color windowGlow = new Color();
   private final float[] sunLinear = new float[3];
   private final float[] skyFill = new float[3];
   private final float[] groundFill = new float[3];
   private final float[] horizonEnv = new float[3];
   private final float[] zenithEnv = new float[3];
   private ModelBatch batch;
   private ModelBatch depthBatch;
   private ModelBatch decalBatch;
   private Texture decalTexture;
   private Model decalQuad;
   private Material shadowDecalMat;
   private Material lampPoolMat;
   private Material headlightPoolMat;
   private Material brakePoolMat;
   private Material cyanPoolMat;
   private Material musicGlowMat;
   private final Array<ModelInstance> decals = new Array();
   private final Array<ModelInstance> decalPool = new Array();
   private int decalCursor;
   private PedestrianBatch pedestrianBatch;
   private final HashMap<String, Float> packedColors = new HashMap<>();
   private ScenicShaderProvider scenicShaders;
   private float wetness;
   private float humanX;
   private float humanZ;
   private float humanYaw;
   private float humanSin;
   private float humanCos;
   private float humanScale;
   private float humanBase;
   private int visibleTrees;
   private int visiblePeople;
   private int visibleBeasts;
   private final ArrayList<JourneyApplication.TreeVisual> buildingTrees = new ArrayList<>();
   private final ArrayList<JourneyApplication.LampPool> buildingLampPools = new ArrayList<>();
   private final ArrayList<JourneyApplication.MediaBoard> buildingMediaBoards = new ArrayList<>();
   private final ArrayList<Model> buildingModels = new ArrayList<>();
   private final Vector3 segmentA = new Vector3();
   private final Vector3 segmentB = new Vector3();
   private final Vector3 segmentDirection = new Vector3();
   private final Quaternion segmentRotation = new Quaternion();
   private final Array<Material> windowMaterials = new Array();
   private static final String[] LEAVES = new String[]{"547451", "64845a", "789363", "4a6c51", "8a9f6e"};
   private static final String[] SHIRTS = new String[]{"a95f4f", "d8bc79", "557b8b", "eee4cd", "71886a", "665d79", "c18459", "386a66"};
   private static final String[] SKINS = new String[]{"d5a27b", "b9815f", "84583f", "68472f", "edc3a0"};
   private static final String[] TROUSERS = new String[]{"3d4c56", "666959", "555361"};
   private final LinkedHashMap<Integer, JourneyApplication.WorldTile> tiles = new LinkedHashMap<>();
   private VehicleModels vehicles;
   private CraftModels craftModels;
   private Overlays overlays;
   private float goldenNow;
   private final Vector3 towardSun = new Vector3();
   private PerspectiveCamera camera;
   private Environment environment;
   private DirectionalLight sun;
   private DirectionalShadowLight shadow;
   private PointLight headlight;
   private boolean created = false;
   private boolean disposed = false;
   private boolean firstCamera = true;
   private boolean expressway;
   private static final float SHIFT = 5.3F;
   private static final float EDGE = 11.3F;
   private final Matrix4 mirror = new Matrix4().scl(-1.0F, 1.0F, 1.0F);
   private double origin = 0.0;
   private float saveClock = 0.0F;
   private float statusClock = 0.0F;
   private float night = 0.0F;
   private int cacheBuilds = 0;
   private int maxTiles = 0;
   private int actualDepthBits = 0;
   private List<JourneySimulation.Station> nearbyStations;
   private JourneyPlatform.Snapshot snapshot;
   private MapCorridor corridor;
   private final FlagSet flags;
   private String activeChapterId = "legacy";
   private long lastAndroidFrameNanos = 0L;
   private boolean resumeZeroDelta = false;
   private static final long ATTR = 9L;
   private static final long ATTR_UV = 25L;
   private static final String GRASS = "81966f";
   private static final String ROAD = "485257";
   private static final String CREAM = "dedcc4";
   private static final String RED = "aa614c";
   private static final String GLASS = "36525d";
   private static final String DARK = "29464b";
   private final MatchSimulation match;
   private final Vector3 q00 = new Vector3();
   private final Vector3 q10 = new Vector3();
   private final Vector3 q11 = new Vector3();
   private final Vector3 q01 = new Vector3();
   private final Vector3 qNormal = new Vector3();
   private final VertexInfo v1 = new VertexInfo();
   private final VertexInfo v2 = new VertexInfo();
   private final VertexInfo v3 = new VertexInfo();
   private boolean frontWall;
   private static final boolean PLAIN_FRONTS = Boolean.getBoolean("journey.plainFronts");
   private Texture landmarkAtlas;
   private Material landmarkMaterial;
   private final HashMap<String, int[]> landmarkCells = new HashMap<>();
   private final Matrix4 lmShift = new Matrix4();
   private float[] turnLine;
   private final Matrix4 planTurn = new Matrix4();
   private final Matrix4 planPart = new Matrix4();
   private static final float FORK_FROM = 80.0F;
   private static final float FORK_PAST = 96.0F;
   private final HashMap<Integer, float[]> forkTables = new HashMap<>();
   private float forkTurn;
   private static final float PITCH_X = -68.0F;
   private static final float PITCH_W = 22.0F;
   private static final float PITCH_L = 34.0F;
   private final float[] ball = new float[2];
   private final float[] spot = new float[2];
   private static final float[][] FORMATION = new float[][]{
      {0.0F, -0.94F},
      {-0.62F, -0.6F},
      {-0.2F, -0.66F},
      {0.2F, -0.66F},
      {0.62F, -0.6F},
      {-0.66F, -0.26F},
      {-0.22F, -0.3F},
      {0.22F, -0.3F},
      {0.66F, -0.26F},
      {-0.26F, 0.1F},
      {0.26F, 0.1F}
   };
   private int visiblePlayers;
   private static final String BAND_DARK = "1f2123";
   private static final String BAND_LIGHT = "e4e2d8";
   private static final String STEEL_BLUE = "2c5fa6";
   private static final String CONCRETE = "b3b1a6";
   private static final int MAINLAND = 0;
   private static final int LAGOON = 1;
   private static final int IKOYI = 2;
   private static final int LINK = 3;
   private static final int ISLAND = 4;
   private static final float PLAZA_Z = 36.0F;
   private final Array<ModelInstance> marketItems = new Array();
   private final Array<ModelInstance> festiveItems = new Array();
   private boolean avenue;
   private int blockScheme = -1;
   private boolean blockStoops;
   private boolean blockBare;
   private static final String GRANITE = "978d7b";
   private static final String GRANITE_LIGHT = "aba18d";
   private static final String EL_STEEL = "2f4a40";
   private static final String CAB = "f2c230";
   private static final String PARK_GRASS = "4f7743";
   private static final float EL_DECK = 7.7F;
   private static final float WATER_LOW = -15.0F;
   public static final float UNDER_BRIDGE = 0.75F;
   private float craftX;
   private float craftY;
   private float craftZ;
   private float craftCos;
   private float craftSin;
   private float craftYaw;
   private float craftPitch;
   private float craftPitchCos = 1.0F;
   private float craftPitchSin;
   private boolean craftStatic;
   private static final String[] HULLS = new String[]{"1f2f4a", "23262b", "5a2a26", "2f4a3f", "7a2f2a", "2b3f55"};
   private static final String[] BOOTS = new String[]{"8a2a22", "8a2a22", "23262b", "2f5d50"};
   private static final String[] BANDS = new String[]{"e3b53c", "b3302a", "eef0ee", "2f7d58", "1f4f8f", "e57b25"};
   private static final String[] BOXES = new String[]{"a3432f", "2f5d8a", "3d7a4f", "c98a1e", "d9d9d6", "6b4a8a", "1f6f8a", "7a2f2a"};
   private static final String[] BOX_NAMES = new String[]{"box0", "box1", "box2", "box3", "box4", "box5"};
   private static final float AIRFIELD_LEAD = 62.0F;
   private static final float RUNWAY_X = -64.0F;
   private static final float TAXI_X = -30.0F;
   private static final float TURN_Z = 30.0F;
   private static final float TURN_R = 17.0F;
   private static final float PIER_X0 = 66.0F;
   private static final float PIER_X1 = 180.0F;
   private static final float PIER_DEPTH = 46.0F;
   private static final float SHIP_X = 112.0F;
   private static final String[] LIVERY = new String[]{"1f6f8a", "b3302a", "1f3f7a", "2f7d58", "e57b25", "6b3f8a", "23262b", "c9a227"};
   private static final String[] JETS = new String[]{"jet_twin", "jet_regional", "jet_quad", "turboprop", "jet_freighter"};
   private static final String[] SHIPS = new String[]{"ship_container", "ship_tanker", "ship_lpg", "ship_bulk", "ship_lng", "ship_carcarrier"};
   private final float[] jet = new float[6];
   private static final double ARRIVAL = 26.800786123447388;
   private boolean jetArrives;
   private boolean jetAloft;
   private float jetDir = 1.0F;
   private JourneySimulation.Chunk airportChunk;
   private JourneySimulation.Chunk harbourChunk;
   private long airportCue = Long.MIN_VALUE;
   private long harbourCue = Long.MIN_VALUE;
   private double airportStart;
   private double harbourStart;
   private float cut;
   private float cutLift;
   private float cutBack;
   private float cutWide;
   private final Vector3 cutPoint = new Vector3();
   private final float[] tow = new float[9];
   private double cutClock = -1.0E9;
   private float cutHold;
   private static final String[] DOGS = new String[]{"b98a52", "3a2f28", "e8dcc6", "7a5a3c", "1f1f22"};
   private static final String[] GOATS = new String[]{"efe9dc", "8a6a4a", "2b2622", "c9b79a"};
   private static final String[] HENS = new String[]{"c98a3c", "efe9dc", "5a3a22", "2a2a2a"};
   private static final String[] CATS = new String[]{"d9853a", "2b2b2e", "e9e4d8", "8d8780"};
   private static final String[] PIGEONS = new String[]{"7d8794", "9aa3ad", "5d6470"};
   private static final int[] EVENT_HOSTS = MomentDirector.EVENT_HOSTS;
   private static final int PARTY = 0;
   private static final int MATCH = 1;
   private static final int ROADWORKS = 2;
   private static final int FAIR = 3;
   private static final int CARLOT = 4;
   private static final int FUNFAIR = 5;
   private static final int EVENTS = MomentDirector.LEGACY_EVENTS;
   private final MomentDirector momentDirector = new MomentDirector();
   private final LagosMoments.UpNepaStateMachine upNepa = new LagosMoments.UpNepaStateMachine();
   private static final String[] GAY = new String[]{"e0457b", "e3b53c", "2f9d8f", "6b4fb3", "e57b25", "3f78d0", "d94a36", "58b368"};
   private final HashMap<Integer, Float> eventPlots = new HashMap<>();
   private static final int FORCED_EVENT = Integer.getInteger("journey.event", -1);
   private String eventSays;
   private static final String[] PARKED_PAINT = new String[]{"d9dcd8", "2b2e33", "2f5d8a", "9aa0a2", "7a2f2a", "c9b98a", "23395d"};
   private final float[] walk = new float[3];
   private static final float[][] ROUND = new float[][]{{-1.45F, 0.3F}, {-1.45F, 3.3F}, {1.75F, 3.3F}, {1.75F, 1.9F}};
   private static final float[][] IDLE = new float[][]{{4.15F, -3.9F}, {3.3F, -0.6F}, {3.4F, 6.6F}, {3.3F, -0.6F}};
   private static final float[] IDLE_HOLD = new float[]{11.0F, 5.0F, 8.0F, 4.0F};
   private static final float[] IDLE_FACE = new float[]{90.0F, -90.0F, 180.0F, -90.0F};
   private boolean driverMoving;
   private int driverSpot = -1;
   private static final boolean LINEUP = Boolean.getBoolean("journey.lineup");
   private double setDownStart = -1.0E9;
   private double setDownZ;
   private long setDownId;
   private final float[] doorOpen = new float[4];
   private static final float[][] VENUE_IN = new float[][]{{2.1F, -4.6F}, {-1.4F, -3.5F}, {-1.62F, -0.7F}};
   private static final float[][] VENUE_OUT = new float[][]{
      {-1.62F, -0.7F}, {-1.4F, -3.5F}, {1.7F, -3.0F}, {7.0F, -3.0F}, {9.5F, -4.8F}, {14.0F, -6.2F}, {14.5F, -11.3F}
   };
   private boolean setDownDoor;
   private float slowestBuild;
   private int slowestLap = -1;
   private static final float STOP_CALL = 24.0F;
   private final HashMap<Long, double[]> stopCalls = new HashMap<>();
   private final HashMap<Long, float[]> hawkerAt = new HashMap<>();
   private int busRiders;
   private int hawkersSelling;
   private int busRiderFrames;
   private int hawkerSaleFrames;
   private static final String[] HAIR = new String[]{"1c1714", "241a14", "2a1f18", "3b2a1e", "5a4630", "8a7a66", "b08d5a"};
   private static final String[] COATS = new String[]{"2f3640", "3d4852", "5b5246", "7a6a55", "26323f", "4a3f3a", "6b2f2f", "2f4a3f", "8a8375"};
   private static final String[] BRIGHTS = new String[]{
      "d9463a", "e9b53a", "2f8f6a", "2f6fb5", "8a3fa0", "e07a2e", "f0ece0", "1f8a8a", "c93f7a", "4a9a3a", "f2d04a", "7a2f2a"
   };
   private static final String[] SHOES = new String[]{"26221f", "3f3a34", "5a4634", "e8e4da", "2f3a4a"};
   private final float[][] leg = new float[2][6];
   private boolean marketNow;
   private boolean festiveNow;
   private int heroColor = -2;
   private String heroPaint;
   private static final String[] FLYOVER_PAINT = new String[]{"d9d9d6", "1d1f22", "8a8f93", "7a1f1c", "23395d", "c9c2ad", "2f5d50", "b9b9b9"};
   private float baseFov = 44.0F;
   private double venueAt = Double.NaN;
   private final RoadBend roadBend = new RoadBend();
   private final BodyResponse.State heroBody = new BodyResponse.State();
   private double lastHeroMetricLateral = Double.NaN;
   private double lastHeroMetricLatVel;
   private float lastFrameDt = 0.033333335F;
   private final Vector3 bentCenter = new Vector3();
   private static final double GOAL_SHOW = 5.0;
   private int goalChunk = Integer.MIN_VALUE;
   private double goalStart = -1.0E9;
   private double goalAt;
   private boolean goalWas;
   private final float[] gNow = new float[2];
   private final float[] gThen = new float[2];
   private static final float[] G_STRIKER = new float[]{0.0F, -7.0F, -14.0F, 1.75F, -2.6F, -23.6F, 2.5F, -2.2F, -25.2F, 5.2F, 8.5F, -27.5F};
   private static final float[] G_MATE = new float[]{0.0F, -12.0F, -17.0F, 2.4F, -8.0F, -26.0F, 5.2F, 5.2F, -26.2F};
   private static final float[] G_BACK_A = new float[]{0.0F, -4.6F, -12.2F, 1.9F, -1.2F, -21.8F, 2.7F, -0.8F, -23.5F, 5.2F, -0.7F, -23.7F};
   private static final float[] G_BACK_B = new float[]{0.0F, 4.6F, -19.2F, 1.85F, -0.1F, -25.9F, 2.5F, -0.6F, -26.8F, 5.2F, -0.6F, -26.9F};
   private final float[] gBall = new float[3];
   private final float[] gS = new float[4];
   private final float[] gM = new float[4];
   private final float[] gA = new float[4];
   private final float[] gB = new float[4];
   private final float[] gPose = new float[16];
   private ModelCache matchCache;
   private final Array<Material> matchWindows = new Array();
   private final Array<Renderable> matchScratch = new Array();
   private final ArrayList<JourneyApplication.TreeVisual> matchTrees = new ArrayList<>();
   private Texture matchAtlas;
   private Material matchMaterial;
   private final HashMap<String, int[]> matchCells = new HashMap<>();
   private final Vector3 matchFloodlight = new Vector3(-0.38F, -1.0F, -0.22F).nor();
   private final Vector3 matchPull = new Vector3();
   private int visibleMatchPlayers;
   private float boardX;
   private float boardZ;
   private float boardDX;
   private float boardDZ;
   private float boardYaw;
   private static final String[] SIDE_SHIRT = new String[]{"d6302c", "2c5cbe", "e8b82e", "2e9a58", "f1efe8", "6fb6e6"};
   private static final String[] SIDE_SHORTS = new String[]{"f4f1e6", "f4f1e6", "1d1d22", "f4f1e6", "20284a", "2a3f6e"};
   private static final String[][] KIT = new String[][]{
      {"f1efe8", "20284a"}, {"e2574c", "f4f1e6"}, {"3a7fd0", "f4f1e6"}, {"f0c83c", "1d1d22"}, {"2e9a58", "f4f1e6"}, {"f1efe8", "9a2a2a"}
   };

   @Override
   public void onPresentationEvent(PresentationEvents.State state) {
      this.presentationState = state == null ? PresentationEvents.State.DEFAULT : state;
   }

   public JourneyApplication(JourneyPlatform platform) {
      this(platform, WorldProfile.RIVERSIDE, FlagSet.defaults());
   }

   public JourneyApplication(JourneyPlatform platform, WorldProfile profile) {
      this(platform, profile, FlagSet.defaults());
   }

   public JourneyApplication(JourneyPlatform platform, WorldProfile profile, FlagSet flags) {
      if (platform == null) {
         throw new IllegalArgumentException("platform required");
      } else {
         this.platform = platform;
         this.flags = flags == null ? FlagSet.defaults() : flags;
         this.simulation = new JourneySimulation(profile);
         this.match = profile.match() < 0 ? null : new MatchSimulation(profile.match(), profile.seed);
      }
   }

   public boolean isSchemaV2Active() {
      return this.simulation != null && this.simulation.isPackBacked();
   }

   public String activeChapterId() {
      return this.activeChapterId;
   }

   public MatchSimulation getMatch() {
      return this.match;
   }

   public void advance(double seconds, boolean charging, int battery) {
      if (this.match != null) {
         this.match.advance(seconds, charging, battery);
      } else {
         this.simulation.advance(seconds, charging, battery);
      }
   }

   public JourneySimulation getSimulation() {
      return this.simulation;
   }

   public void checkpoint() {
      this.platform.save(this.match != null ? this.match.toJson() : this.simulation.toJson());
      this.saveClock = 0.0F;
   }

   public void create() {
      if (this.match != null) {
         this.match.restore(this.platform.load());
      } else {
         this.simulation.restore(this.platform.load());
      }

      this.snapshot = this.platform.snapshot();
      this.scenicShaders = new ScenicShaderProvider();
      this.scenicShaders.setBend(this.roadBend);
      this.batch = new ModelBatch(this.scenicShaders);
      this.decalBatch = new ModelBatch(this.scenicShaders.decalProvider());
      this.decalTexture = new Texture(new JourneyApplication.RadialTextureData());
      this.decalTexture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      this.shadowDecalMat = new Material(
         new Attribute[]{
            ColorAttribute.createDiffuse(0.03F, 0.04F, 0.06F, 1.0F),
            TextureAttribute.createDiffuse(this.decalTexture),
            new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.54F),
            new DepthTestAttribute(GL20.GL_LEQUAL, false),
            IntAttribute.createCullFace(GL20.GL_NONE)
         }
      );
      this.lampPoolMat = this.additiveDecalMaterial(1.0F, 0.78F, 0.42F);
      this.headlightPoolMat = this.additiveDecalMaterial(1.0F, 0.95F, 0.82F);
      this.brakePoolMat = this.additiveDecalMaterial(1.0F, 0.16F, 0.1F);
      this.cyanPoolMat = this.additiveDecalMaterial(0.48F, 0.86F, 1.0F);
      this.musicGlowMat = this.additiveDecalMaterial(1.0F, 0.72F, 0.36F);
      this.pedestrianBatch = new PedestrianBatch();
      MeshBuilder dg = new MeshBuilder();
      dg.begin(25L, 4);
      dg.setUVRange(0.0F, 0.0F, 1.0F, 1.0F);
      this.q00.set(-0.5F, 0.0F, -0.5F);
      this.q10.set(0.5F, 0.0F, -0.5F);
      this.q11.set(0.5F, 0.0F, 0.5F);
      this.q01.set(-0.5F, 0.0F, 0.5F);
      dg.rect(this.q00, this.q01, this.q11, this.q10, this.qNormal.set(0.0F, 1.0F, 0.0F));
      Mesh decalMesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, dg.getNumVertices(), dg.getNumIndices(), dg.getAttributes());
      dg.end(decalMesh);
      this.builder.begin();
      this.builder.part("decal", decalMesh, 4, this.shadowDecalMat);
      this.decalQuad = this.builder.end();
      this.wetness = this.snapshot.weatherMode == 2 ? 1.0F : 0.0F;
      this.environment = new Environment();
      this.expressway = this.simulation.profile().expressway;
      this.avenue = "nyc".equals(this.simulation.profile().id);
      boolean rigidV2 = this.flags.isEnabled(FlagSet.RENDER_RIGID_V2);
      this.vehicles = new VehicleModels(this.expressway, rigidV2);
      if (rigidV2 && this.match == null) {
         this.vehicles.setRigidBend(this.roadBend);
      }
      this.craftModels = new CraftModels();
      this.overlays = new Overlays(this.simulation.profile().id);
      this.overlays.bend = this.roadBend;
      if (this.expressway) {
         for (String name : this.avenue
            ? new String[]{"tug", "barge", "ferry", "coaster", "speedboat", "seaplane", "helicopter"}
            : new String[]{"canoe", "waterbus", "speedboat", "helicopter"}) {
            this.craftModels.preload(name);
         }
      }

      if (this.simulation.profile().kit != null) {
         this.kit = new CityKit(this.simulation.profile().kit, this.simulation.profile().expressway);
         FileHandle anchorsFile = Gdx.files.internal("proprietary/" + this.simulation.profile().id + "/anchors.json");
         if (anchorsFile.exists()) {
            this.homeAnchor = HomeApartment.parseAnchor(anchorsFile.readString("UTF-8"));
         }
      }

      if (this.expressway) {
         boolean loadedV2 = false;
         if (this.flags.isEnabled(FlagSet.ROUTE_SCHEMA_V2)) {
            loadedV2 = this.loadSchemaV2Chapter(null);
         }
         if (!loadedV2) {
            FileHandle routeFile = Gdx.files.internal("routes/" + this.simulation.profile().id + "_corridor.json");
            if (routeFile.exists()) {
               this.corridor = MapCorridor.parse(routeFile.readString("UTF-8"));
               if (this.corridor != null) {
                  this.simulation.setCorridor(this.corridor);
               }
            }
         }
      }

      this.loadLandmarks();
      if (this.match != null) {
         this.scenicShaders.setBend(null);
         this.vehicles.setRigidBend(null);
         this.overlays.bend = null;
         this.loadMatchSheet();
      }

      this.environment.set(new ColorAttribute(ColorAttribute.AmbientLight, 0.65F, 0.67F, 0.59F, 1.0F));

      try {
         this.shadow = new RecoverableShadowLight(1024, 1024, 95.0F, 95.0F, 1.0F, 150.0F);
         this.shadow.set(1.0F, 0.92F, 0.73F, -0.6F, -1.0F, -0.35F);
         this.sun = this.shadow;
         this.depthBatch = new ModelBatch(this.scenicShaders.depthProvider());
         this.environment.add(this.shadow);
         this.environment.shadowMap = this.shadow;
      } catch (RuntimeException var5) {
         this.shadow = null;
         this.sun = new DirectionalLight().set(1.0F, 0.92F, 0.73F, -0.6F, -1.0F, -0.35F);
         this.environment.add(this.sun);
         this.platform.report("Shadow map unavailable; using directional lighting");
      }

      this.headlight = new PointLight().set(1.0F, 0.83F, 0.48F, 0.0F, 1.0F, 0.0F, 0.0F);
      this.environment.add(this.headlight);
      this.camera = new PerspectiveCamera(44.0F, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      this.camera.near = 3.0F;
      this.camera.far = 240.0F;
      IntBuffer depth = BufferUtils.newIntBuffer(1);
      Gdx.gl.glGetIntegerv(3414, depth);
      this.actualDepthBits = depth.get(0);
      Gdx.app.log("LongWayHome", "Depth bits=" + this.actualDepthBits + ", camera near=3 far=240");
      this.created = true;
      this.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      this.platform.report("3D journey ready");
   }

   private boolean loadSchemaV2Chapter(String requestedChapterId) {
      try {
         FileHandle manifestFile = Gdx.files.internal("routes/chapters.json");
         if (!manifestFile.exists()) {
            this.platform.report("Schema v2 routes/chapters.json missing");
            return false;
         }
         Map<String, Object> root = CorridorJson.parseObject(manifestFile.readString("UTF-8"));
         Map<String, Object> cities = CorridorJson.requiredObject(root, "cities");
         String cityId = this.simulation.profile().id;
         Map<String, Object> citySpec = CorridorJson.optionalObject(cities, cityId);
         if (citySpec == null) {
            return false;
         }
         String targetId = (requestedChapterId == null || requestedChapterId.isEmpty())
               ? CorridorJson.requiredNonEmptyString(citySpec, "defaultChapter")
               : requestedChapterId;
         List<Map<String, Object>> chapters = CorridorJson.requiredObjectArray(citySpec, "chapters");
         String chapterFile = null;
         for (int i = 0; i < chapters.size(); i++) {
            Map<String, Object> entry = chapters.get(i);
            if (targetId.equals(CorridorJson.optionalString(entry, "id", ""))) {
               chapterFile = CorridorJson.requiredNonEmptyString(entry, "file");
               break;
            }
         }
         if (chapterFile == null) {
            this.platform.report("Schema v2 chapter not listed: " + cityId + "/" + targetId);
            return false;
         }
         FileHandle packHandle = Gdx.files.internal(chapterFile);
         if (!packHandle.exists()) {
            this.platform.report("Schema v2 pack file missing: " + chapterFile);
            return false;
         }
         PackResult res = CityPack.load(packHandle.readString("UTF-8"));
         if (res.isRejected()) {
            this.platform.report("Schema v2 chapter rejected [" + res.code() + "]: " + res.reason());
            return false;
         }
         CityPack pack = res.pack();
         this.simulation.setChapterPlan(new PackChapterPlan(pack));
         this.corridor = this.simulation.corridor();
         this.activeChapterId = pack.chapter();
         return true;
      } catch (RuntimeException e) {
         this.platform.report("Schema v2 load failed: " + e.getMessage());
         return false;
      }
   }

   private boolean shouldCutSchemaV2Chapter() {
      if (this.simulation == null || !this.simulation.isPackBacked()) {
         return false;
      }
      if (this.simulation.isChapterComplete()) {
         return true;
      }
      if (this.simulation.nextChapter() == null || !(this.simulation.chapterPlan() instanceof PackChapterPlan)) {
         return false;
      }
      CityPack pack = ((PackChapterPlan)this.simulation.chapterPlan()).pack();
      return !pack.closed() && this.simulation.position() >= Math.max(0.0, pack.length() - 320.0);
   }

   private void cutToNextChapter() {
      CityPack.NextChapter nxt = this.simulation.nextChapter();
      if (nxt == null || nxt.chapter == null || nxt.chapter.isEmpty()) {
         return;
      }
      for (JourneyApplication.WorldTile tile : this.tiles.values()) {
         tile.dispose();
      }
      this.tiles.clear();
      this.origin = 0.0;
      this.firstCamera = true;
      if (this.loadSchemaV2Chapter(nxt.chapter)) {
         this.platform.report("Chapter cut -> " + this.activeChapterId);
      }
   }

   private static void loft(MeshBuilder g, float[][] rings, int around) {
      Vector3 p = new Vector3();
      Vector3 n = new Vector3();
      Vector3 along = new Vector3();
      Vector3 round = new Vector3();
      short[][] index = new short[rings.length][around + 1];

      for (int i = 0; i < rings.length; i++) {
         float[] r = rings[i];
         float[] lo = rings[Math.max(0, i - 1)];
         float[] hi = rings[Math.min(rings.length - 1, i + 1)];

         for (int k = 0; k <= around; k++) {
            double a = (Math.PI * 2) * k / around;
            float c = (float)Math.cos(a);
            float s = (float)Math.sin(a);
            p.set(at(r, 3) + r[1] * c, r[0], at(r, 4) + r[2] * s);
            along.set(at(hi, 3) + hi[1] * c - at(lo, 3) - lo[1] * c, hi[0] - lo[0], at(hi, 4) + hi[2] * s - at(lo, 4) - lo[2] * s);
            round.set(-Math.max(r[1], 0.02F) * s, 0.0F, Math.max(r[2], 0.02F) * c);
            n.set(along).crs(round).nor();
            index[i][k] = g.vertex(p, n, null, null);
         }
      }

      for (int i = 0; i + 1 < rings.length; i++) {
         for (int k = 0; k < around; k++) {
            g.rect(index[i][k], index[i + 1][k], index[i + 1][k + 1], index[i][k + 1]);
         }
      }
   }

   private static float at(float[] ring, int i) {
      return ring.length > i ? ring[i] : 0.0F;
   }

   static void buildShape(MeshBuilder geometry, String shape) {
      if (shape.startsWith("crown")) {
         int variant = shape.charAt(shape.length() - 1) - '0';
         Matrix4 transform = new Matrix4();

         for (int k = 0; k < 9; k++) {
            double angle = k * 2.39996 + variant * 0.71;
            float spread = k == 0 ? 0.0F : 0.21F + (float)JourneySimulation.noise(variant * 41 + k * 7) * 0.09F;
            float y = k == 0 ? 0.12F : (float)JourneySimulation.noise(variant * 61 + k * 13) * 0.52F - 0.25F;
            float size = 0.49F + (float)JourneySimulation.noise(variant * 97 + k * 31) * 0.16F;
            transform.setToTranslation((float)Math.cos(angle) * spread, y, (float)Math.sin(angle) * spread)
               .scale(size, size * (0.83F + (float)JourneySimulation.noise(k + variant) * 0.4F), size);
            geometry.setVertexTransform(transform);
            geometry.sphere(1.0F, 1.0F, 1.0F, 8, 6);
         }

         geometry.setVertexTransform(new Matrix4());
      } else if (shape.equals("spruce")) {
         Matrix4 transform = new Matrix4();

         for (int k = 0; k < 6; k++) {
            float width = 1.08F - k * 0.145F;
            transform.setToTranslation(0.0F, -0.27F + k * 0.135F, 0.0F).rotate(Vector3.Y, k * 19).scale(width, 0.43F, width);
            geometry.setVertexTransform(transform);
            geometry.cone(1.0F, 1.0F, 1.0F, 9);
         }

         geometry.setVertexTransform(new Matrix4());
      } else if (shape.equals("cylinder") || shape.equals("bark")) {
         geometry.cylinder(1.0F, 1.0F, 1.0F, 10);
      } else if (shape.equals("sphere")) {
         geometry.sphere(1.0F, 1.0F, 1.0F, 10, 7);
      } else if (shape.equals("cone")) {
         geometry.cone(1.0F, 1.0F, 1.0F, 10);
      } else if (shape.equals("limb")) {
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F},
               {-0.47F, 0.3F, 0.3F},
               {-0.4F, 0.44F, 0.44F},
               {-0.2F, 0.5F, 0.5F},
               {0.15F, 0.45F, 0.45F},
               {0.4F, 0.38F, 0.38F},
               {0.47F, 0.26F, 0.26F},
               {0.5F, 0.0F, 0.0F}
            },
            8
         );
      } else if (shape.equals("torso")) {
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F},
               {-0.49F, 0.3F, 0.34F},
               {-0.42F, 0.37F, 0.43F},
               {-0.2F, 0.38F, 0.45F},
               {0.05F, 0.43F, 0.49F, 0.0F, 0.02F},
               {0.25F, 0.49F, 0.47F},
               {0.36F, 0.5F, 0.4F},
               {0.43F, 0.4F, 0.32F},
               {0.48F, 0.2F, 0.22F},
               {0.5F, 0.0F, 0.0F}
            },
            12
         );
      } else if (shape.equals("torsoF")) {
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F},
               {-0.49F, 0.36F, 0.36F},
               {-0.4F, 0.4F, 0.43F},
               {-0.18F, 0.33F, 0.4F},
               {0.08F, 0.4F, 0.5F, 0.0F, 0.04F},
               {0.24F, 0.45F, 0.46F},
               {0.36F, 0.47F, 0.38F},
               {0.43F, 0.36F, 0.3F},
               {0.48F, 0.19F, 0.2F},
               {0.5F, 0.0F, 0.0F}
            },
            12
         );
      } else if (shape.equals("hips")) {
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F},
               {-0.46F, 0.34F, 0.36F},
               {-0.25F, 0.48F, 0.48F},
               {0.05F, 0.5F, 0.5F},
               {0.35F, 0.46F, 0.47F},
               {0.47F, 0.32F, 0.34F},
               {0.5F, 0.0F, 0.0F}
            },
            10
         );
      } else if (shape.equals("head")) {
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F, 0.0F, 0.1F},
               {-0.47F, 0.16F, 0.18F, 0.0F, 0.1F},
               {-0.36F, 0.3F, 0.33F, 0.0F, 0.07F},
               {-0.2F, 0.4F, 0.42F, 0.0F, 0.04F},
               {0.0F, 0.47F, 0.48F, 0.0F, 0.01F},
               {0.2F, 0.5F, 0.5F, 0.0F, -0.01F},
               {0.36F, 0.44F, 0.46F, 0.0F, -0.02F},
               {0.46F, 0.28F, 0.3F, 0.0F, -0.02F},
               {0.5F, 0.0F, 0.0F, 0.0F, -0.02F}
            },
            12
         );
      } else if (shape.equals("skirt")) {
         loft(
            geometry,
            new float[][]{{-0.5F, 0.0F, 0.0F}, {-0.495F, 0.5F, 0.5F}, {-0.2F, 0.47F, 0.48F}, {0.2F, 0.4F, 0.42F}, {0.47F, 0.33F, 0.36F}, {0.5F, 0.0F, 0.0F}},
            12
         );
      } else if (shape.equals("wrap")) {
         loft(geometry, new float[][]{{0.0F, 0.5F, 0.52F}, {0.2F, 0.58F, 0.58F}, {0.45F, 0.64F, 0.6F}, {0.6F, 0.5F, 0.5F}, {0.68F, 0.0F, 0.0F}}, 12);
      } else if (shape.equals("hair")) {
         geometry.setVertexTransform(new Matrix4().rotate(Vector3.X, -20.0F));
         loft(
            geometry,
            new float[][]{
               {-0.08F, 0.52F, 0.53F}, {0.1F, 0.54F, 0.55F}, {0.25F, 0.5F, 0.52F}, {0.38F, 0.4F, 0.42F}, {0.47F, 0.24F, 0.26F}, {0.52F, 0.0F, 0.0F}
            },
            12
         );
         geometry.setVertexTransform(new Matrix4());
      } else if (shape.equals("shoe")) {
         geometry.setVertexTransform(new Matrix4().rotate(Vector3.X, 90.0F));
         loft(
            geometry,
            new float[][]{
               {-0.5F, 0.0F, 0.0F},
               {-0.46F, 0.32F, 0.34F},
               {-0.25F, 0.42F, 0.46F},
               {0.05F, 0.47F, 0.42F},
               {0.3F, 0.5F, 0.32F},
               {0.45F, 0.36F, 0.22F},
               {0.5F, 0.0F, 0.0F}
            },
            8
         );
         geometry.setVertexTransform(new Matrix4());
      } else {
         geometry.box(1.0F, 1.0F, 1.0F);
      }
   }

   private Model model(String shape, String color, boolean emissive) {
      String key = shape + color + (emissive ? "e" : "");
      Model result = this.models.get(key);
      if (result != null) {
         return result;
      } else if (shape.startsWith("glyph:")) {
         result = this.glyphModel(shape.substring(6));
         this.models.put(key, result);
         return result;
      } else {
         boolean sliced = shape.endsWith("~");
         if (sliced) {
            shape = shape.substring(0, shape.length() - 1);
         }

         Color c = Color.valueOf(color);
         Material m = new Material(new Attribute[]{ColorAttribute.createDiffuse(c)});
         if (emissive) {
            m.set(ColorAttribute.createEmissive(new Color(c).mul(0.72F)));
         } else {
            m.set(ColorAttribute.createSpecular(0.09F, 0.1F, 0.1F, 1.0F), FloatAttribute.createShininess(28.0F));
         }

         float surface = shape.equals("asphalt")
            ? 1.0F
            : (
               shape.equals("grass")
                  ? 2.0F
                  : (shape.equals("paving") ? 3.0F : (shape.equals("water") ? 4.0F : (shape.equals("roof") ? 5.0F : (shape.equals("bark") ? 6.0F : 0.0F))))
            );
         if (surface > 0.0F) {
            m.set(new ScenicShaderProvider.SurfaceAttribute(surface));
         }

         if (shape.equals("glass") || shape.equals("pane")) {
            m.set(ColorAttribute.createSpecular(0.48F, 0.56F, 0.59F, 1.0F), FloatAttribute.createShininess(72.0F));
            if (shape.equals("glass")) {
               m.id = "journey-window";
               m.set(ColorAttribute.createEmissive(0.0F, 0.0F, 0.0F, 1.0F));
               this.windowMaterials.add(m);
            }
         }

         MeshBuilder geometry = new MeshBuilder();
         geometry.begin(9L, 4);
         if (sliced) {
            Matrix4 slice = new Matrix4();

            for (int k = 0; k < 16; k++) {
               slice.setToTranslation(0.0F, 0.0F, -0.5F + (k + 0.5F) / 16.0F).scale(1.0F, 1.0F, 0.0625F);
               geometry.setVertexTransform(slice);
               geometry.box(1.0F, 1.0F, 1.0F);
            }

            geometry.setVertexTransform(new Matrix4());
         } else {
            buildShape(geometry, shape);
         }

         Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, geometry.getNumVertices(), geometry.getNumIndices(), geometry.getAttributes());
         geometry.end(mesh);
         this.builder.begin();
         this.builder.part("shape", mesh, 4, m);
         result = this.builder.end();
         this.models.put(key, result);
         return result;
      }
   }

   private ModelInstance instance(String shape, String color, boolean emit, boolean dynamic) {
      String key = shape + color + (emit ? "e" : "");
      Model mod = this.model(shape, color, emit);
      if (!dynamic) {
         return new ModelInstance(mod);
      } else {
         Array<ModelInstance> list = this.pools.get(key);
         if (list == null) {
            list = new Array();
            this.pools.put(key, list);
         }

         Integer n = this.poolUsed.get(key);
         int i = n == null ? 0 : n;
         if (i >= list.size) {
            list.add(new ModelInstance(mod));
         }

         this.poolUsed.put(key, i + 1);
         return (ModelInstance)list.get(i);
      }
   }

   private static boolean slices(String shape, float d, float yaw, float roll) {
      return d > 14.0F
         && yaw == 0.0F
         && roll == 0.0F
         && (
            shape.equals("box")
               || shape.equals("asphalt")
               || shape.equals("paving")
               || shape.equals("grass")
               || shape.equals("water")
               || shape.equals("glass")
               || shape.equals("pane")
               || shape.equals("roof")
         );
   }

   private ModelInstance put(
      Array<ModelInstance> target,
      boolean dynamic,
      String shape,
      String color,
      float x,
      float y,
      float z,
      float w,
      float h,
      float d,
      float yaw,
      float roll,
      boolean emit
   ) {
      if (!dynamic && slices(shape, d, yaw, roll)) {
         shape = shape + "~";
      }

      ModelInstance i = this.instance(shape, color, emit, dynamic);
      i.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw).rotate(Vector3.Z, roll).scale(w, h, d);
      target.add(i);
      return i;
   }

   private void box(String color, float x, float y, float z, float w, float h, float d) {
      this.put(this.world, false, "box", color, x, y, z, w, h, d, 0.0F, 0.0F, false);
   }

   private void surfaceBox(String shape, String color, float x, float y, float z, float w, float h, float d) {
      this.put(this.world, false, shape, color, x, y, z, w, h, d, 0.0F, 0.0F, false);
   }

   private void segment(
      Array<ModelInstance> target, boolean dynamic, String shape, String color, float ax, float ay, float az, float bx, float by, float bz, float width
   ) {
      this.segment(target, dynamic, shape, color, ax, ay, az, bx, by, bz, width, false);
   }

   private void segment(
      Array<ModelInstance> target,
      boolean dynamic,
      String shape,
      String color,
      float ax,
      float ay,
      float az,
      float bx,
      float by,
      float bz,
      float width,
      boolean emit
   ) {
      this.segmentA.set(ax, ay, az);
      this.segmentB.set(bx, by, bz);
      this.segmentDirection.set(this.segmentB).sub(this.segmentA);
      float length = this.segmentDirection.len();
      if (!(length < 1.0E-4F)) {
         this.segmentRotation.setFromCross(Vector3.Y, this.segmentDirection.scl(1.0F / length));
         ModelInstance instance = this.instance(shape, color, emit, dynamic);
         instance.transform.setToTranslation((ax + bx) * 0.5F, (ay + by) * 0.5F, (az + bz) * 0.5F).rotate(this.segmentRotation).scale(width, length, width);
         target.add(instance);
      }
   }

   private void tree(float x, float z, float scale, boolean pine, long seed) {
      float height = (pine ? 3.7F : 2.9F) * scale;
      this.put(this.world, false, "bark", "74634d", x, height * 0.5F, z, 0.3F * scale, height, 0.3F * scale, 0.0F, 0.0F, false);
      if (!pine) {
         for (int k = 0; k < 3; k++) {
            double a = k * 2.1 + JourneySimulation.noise(seed + 13L) * 3.0;
            this.segment(
               this.world,
               false,
               "bark",
               "7e6c50",
               x,
               height * 0.62F,
               z,
               x + (float)Math.cos(a) * 0.9F * scale,
               height + 0.7F * scale,
               z + (float)Math.sin(a) * 0.9F * scale,
               0.13F * scale
            );
         }
      }

      String color = LEAVES[Math.floorMod((int)(seed ^ seed >>> 32), LEAVES.length)];
      if (Math.abs(x) < 31.0F) {
         this.buildingTrees.add(new JourneyApplication.TreeVisual(x, z, scale, pine, seed, color));
      } else {
         this.put(
            this.world,
            false,
            pine ? "spruce" : "crown" + Math.floorMod(seed, 4),
            color,
            x,
            (pine ? 4.1F : 3.7F) * scale,
            z,
            (pine ? 3.7F : 4.9F) * scale,
            (pine ? 6.0F : 4.2F) * scale,
            (pine ? 3.7F : 4.6F) * scale,
            (float)(seed % 360L),
            0.0F,
            false
         );
      }
   }

   private void shrub(float x, float z, float size, long seed) {
      this.put(
         this.world,
         false,
         "crown" + Math.floorMod(seed, 4),
         LEAVES[Math.floorMod((int)seed, LEAVES.length)],
         x,
         0.55F * size,
         z,
         1.6F * size,
         1.3F * size,
         1.5F * size,
         (float)(seed % 360L),
         0.0F,
         false
      );
   }

   private void bench(float x, float z, float yaw) {
      for (int j = 0; j < 4; j++) {
         this.put(this.world, false, "box", "9d8260", x, 0.62F, z + (j - 1.5F) * 0.12F, 1.8F, 0.11F, 0.095F, yaw, 0.0F, false);
      }

      for (int side : new int[]{-1, 1}) {
         this.box("455a56", x + side * 0.65F, 0.31F, z, 0.09F, 0.62F, 0.45F);
      }

      this.box("9d8260", x, 1.03F, z + 0.27F, 1.8F, 0.54F, 0.1F);
   }

   private void planter(float x, float z, long seed) {
      this.box("aba18a", x, 0.35F, z, 1.7F, 0.7F, 1.1F);
      this.box("685e4b", x, 0.72F, z, 1.5F, 0.05F, 0.9F);
      this.shrub(x, z, 0.8F, seed);

      for (int k = 0; k < 3; k++) {
         this.put(this.world, false, "sphere", k % 2 == 0 ? "cd9a76" : "d6bf81", x + (k - 1) * 0.38F, 1.1F, z - 0.15F, 0.17F, 0.18F, 0.16F, 0.0F, 0.0F, false);
      }
   }

   private static String windowShape(int variant, int slot) {
      return JourneySimulation.noise(variant * 131L + slot * 29L + 5L) < 0.64 ? "glass" : "pane";
   }

   private void house(float x, float z, float w, float h, float d, int variant) {
      String[] walls = new String[]{this.simulation.profile().wallColor, "bcc4bc", "dbd3bc", "bec5bd", "c7a994", "cbd0c3"};
      String wall = walls[Math.floorMod(variant, walls.length)];
      boolean shop = Math.floorMod(variant, 5) == 0;
      this.box(wall, x, h * 0.5F, z, w, h, d);
      this.box("9c9b8b", x, 0.19F, z, w + 0.24F, 0.38F, d + 0.24F);
      if (shop) {
         this.surfaceBox("roof", "687b7a", x, h + 0.16F, z, w + 0.45F, 0.3F, d + 0.45F);
         this.box(wall, x, h + 0.48F, z - d * 0.5F, w + 0.25F, 0.6F, 0.22F);
         this.box("58716b", x, 2.95F, z - d * 0.5F - 0.1F, w * 0.83F, 0.65F, 0.18F);

         for (int k = -2; k <= 2; k++) {
            this.box("d9d4b9", x + k * w * 0.115F, 2.97F, z - d * 0.5F - 0.21F, w * 0.06F, 0.26F, 0.025F);
         }
      } else {
         float ridge = h + 1.35F;
         String roof = variant % 3 == 0 ? "697c7b" : (variant % 3 == 1 ? this.simulation.profile().roofColor : "886957");
         this.put(this.world, false, "roof", roof, x - w * 0.25F, ridge - 0.6F, z, w * 0.62F, 0.25F, d + 0.65F, 0.0F, 31.0F, false);
         this.put(this.world, false, "roof", roof, x + w * 0.25F, ridge - 0.6F, z, w * 0.62F, 0.25F, d + 0.65F, 0.0F, -31.0F, false);
         this.box("b0a48a", x + w * 0.25F, h + 1.6F, z + d * 0.23F, 0.5F, 1.8F, 0.62F);
         this.box("756b5a", x + w * 0.25F, h + 2.53F, z + d * 0.23F, 0.64F, 0.12F, 0.72F);
      }

      for (int row = 0; row < (h > 6.0F ? 2 : 1); row++) {
         for (int q = -1; q <= 1; q++) {
            float wy = shop && row == 0 ? 1.65F : 2.7F + row * 2.3F;
            float wx = x + q * w * 0.27F;
            float ww = shop && row == 0 ? 1.55F : 1.02F;
            float hh = shop && row == 0 ? 1.9F : 1.32F;
            this.box("e1ddc9", wx, wy, z - d * 0.5F - 0.08F, ww + 0.17F, hh + 0.18F, 0.16F);
            this.put(this.world, false, windowShape(variant, row * 3 + q), "36525d", wx, wy, z - d * 0.5F - 0.18F, ww, hh, 0.07F, 0.0F, 0.0F, false);
            this.box("dedcc4", wx, wy, z - d * 0.5F - 0.23F, 0.065F, hh, 0.035F);
            this.box("dedcc4", wx, wy, z - d * 0.5F - 0.23F, ww, 0.065F, 0.035F);
            this.box("b5b2a0", wx, wy - hh * 0.5F - 0.1F, z - d * 0.5F - 0.25F, ww + 0.3F, 0.12F, 0.27F);
         }
      }

      for (int side : new int[]{-1, 1}) {
         for (int q = -1; q <= 1; q++) {
            float wz = z + q * d * 0.28F;
            this.box("dfdcc7", x + side * (w * 0.5F + 0.07F), 2.8F, wz, 0.15F, 1.45F, 1.12F);
            this.put(
               this.world,
               false,
               windowShape(variant, 20 + side * 5 + q),
               "36525d",
               x + side * (w * 0.5F + 0.16F),
               2.8F,
               wz,
               0.07F,
               1.2F,
               0.9F,
               0.0F,
               0.0F,
               false
            );
            this.box("dedcc4", x + side * (w * 0.5F + 0.21F), 2.8F, wz, 0.035F, 1.2F, 0.065F);
         }
      }

      this.box("e1dbc6", x, 1.13F, z - d * 0.5F - 0.09F, 1.43F, 2.3F, 0.14F);
      this.box(variant % 2 == 0 ? "4b665e" : "78584b", x, 1.06F, z - d * 0.5F - 0.18F, 1.14F, 2.12F, 0.13F);
      this.box("b7ae84", x + 0.37F, 1.0F, z - d * 0.5F - 0.26F, 0.08F, 0.1F, 0.04F);
      this.box("a7a796", x, 0.12F, z - d * 0.5F - 0.6F, 1.8F, 0.24F, 0.9F);
      if (shop || variant % 3 == 0) {
         for (int k = 0; k < 7; k++) {
            this.put(
               this.world,
               false,
               "box",
               k % 2 == 0 ? "e7dfc5" : (variant % 2 == 0 ? "a86453" : "547b70"),
               x - w * 0.5F + (k + 0.5F) * w / 7.0F,
               2.65F,
               z - d * 0.5F - 0.85F,
               w / 7.0F,
               0.15F,
               1.6F,
               0.0F,
               -7.0F,
               false
            );
         }
      }

      for (int side : new int[]{-1, 1}) {
         this.box("737b70", x + side * (w * 0.5F + 0.12F), h * 0.5F, z + d * 0.46F, 0.1F, h, 0.1F);
      }

      if (variant % 2 == 0) {
         this.planter(x + w * 0.38F, z - d * 0.5F - 1.15F, variant + 17);
      }
   }

   private void lamp(float x, float z) {
      this.box("526d65", x, 3.5F, z, 0.14F, 7.0F, 0.14F);
      this.box("526d65", x - 0.5F, 6.85F, z, 1.1F, 0.12F, 0.12F);
      this.put(this.world, false, "sphere", "f1d49b", x - 0.9F, 6.65F, z, 0.45F, 0.25F, 0.45F, 0.0F, 0.0F, true);
   }

   private void bridge(float z) {
      this.surfaceBox("water", "608b91", 0.0F, -0.12F, z + 54.0F, 900.0F, 0.1F, 60.0F);
      this.box("aab6a3", 0.0F, -0.4F, z + 54.0F, 13.3F, 0.8F, 61.0F);

      for (int side : new int[]{-1, 1}) {
         this.box("d4d6bb", side * 6.55F, 1.35F, z + 54.0F, 0.2F, 0.18F, 61.0F);
         this.box("bdc8b3", side * 6.55F, 0.65F, z + 54.0F, 0.15F, 0.13F, 61.0F);

         for (int k = 0; k < 16; k++) {
            this.box("c4ccba", side * 6.55F, 0.7F, z + 25.0F + k * 4, 0.2F, 1.5F, 0.22F);
         }
      }

      for (int k = 0; k < 3; k++) {
         this.box("96a695", 0.0F, -2.0F, z + 32.0F + k * 22, 9.0F, 4.0F, 2.0F);
      }
   }

   private void tunnel(float z) {
      this.box("96a883", -16.0F, 3.0F, z + 60.0F, 20.0F, 8.0F, 70.0F);

      for (int k = 0; k < 8; k++) {
         float zz = z + 28.0F + k * 7;

         for (int seg = 0; seg < 9; seg++) {
            double a = Math.PI * seg / 8.0;
            float x = (float)Math.cos(a) * 7.2F;
            float y = 2.5F + (float)Math.sin(a) * 6.5F;
            if (!(x > 3.0F) || k <= 0 || k >= 7) {
               this.put(this.world, false, "box", "a6b098", x, y, zz, 2.9F, 1.0F, 7.1F, 0.0F, (float)(a * 180.0 / Math.PI) - 90.0F, false);
            }
         }

         this.put(this.world, false, "sphere", "f4cf83", -5.8F, 4.9F, zz, 0.4F, 0.25F, 0.35F, 0.0F, 0.0F, true);
      }

      this.box("758b7c", -6.8F, 1.2F, z + 52.0F, 1.0F, 2.5F, 56.0F);
   }

   private void station(float z) {
      this.box("d0c4a3", 22.0F, 0.03F, z, 29.0F, 0.2F, 30.0F);
      this.box("e4d6b7", 23.0F, 0.16F, z, 27.0F, 0.12F, 28.0F);
      this.house(29.0F, z + 7.0F, 7.0F, 4.5F, 7.0F, 1);

      for (float zz : new float[]{z - 8.0F, z + 7.0F}) {
         this.box("718575", 24.0F, 2.9F, zz, 0.25F, 5.8F, 0.25F);
      }

      this.box("f1dfb5", 29.7F, 5.9F, z, 3.3F, 0.35F, 18.0F);
      this.box("aa614c", 24.5F, 5.6F, z - 9.0F, 13.7F, 0.45F, 0.2F);
      this.box("aa614c", 24.5F, 5.6F, z + 9.0F, 13.7F, 0.45F, 0.2F);

      for (float zz : new float[]{z - 5.0F, z + 4.0F}) {
         this.box("be765e", 18.2F, 1.1F, zz, 1.0F, 2.2F, 0.8F);
         this.box("dedcc4", 18.2F, 2.2F, zz, 1.1F, 0.15F, 0.9F);
         this.box("29464b", 17.68F, 1.65F, zz, 0.05F, 0.5F, 0.5F);
         this.put(this.world, false, "box", "b8d59f", 17.64F, 1.68F, zz, 0.025F, 0.18F, 0.3F, 0.0F, 0.0F, true);
      }

      this.box("6f8071", 11.0F, 4.0F, z - 11.0F, 0.2F, 8.0F, 0.2F);
      this.box("aa614c", 11.0F, 7.7F, z - 11.0F, 3.0F, 2.0F, 0.35F);
      this.box("dedcc4", 11.0F, 7.7F, z - 11.2F, 1.3F, 1.0F, 0.1F);
      this.box("aa614c", 11.0F, 7.75F, z - 11.28F, 0.7F, 0.5F, 0.04F);
   }

   private boolean forecourtAt(double worldZ, double clearance) {
      if (this.nearbyStations == null) {
         return false;
      } else {
         for (JourneySimulation.Station station : this.nearbyStations) {
            double d = worldZ - station.position;
            if (this.expressway) {
               d = d < 0.0 ? Math.min(0.0, d + 31.0) : Math.max(0.0, d - 6.0);
            }

            if (Math.abs(d) < clearance) {
               return true;
            }
         }

         return false;
      }
   }

   private boolean mainJunctionAt(JourneySimulation.Chunk chunk, double z) {
      return chunk.terrain == JourneySimulation.Terrain.TOWN && Math.abs(z - (chunk.stopLine() + 10.0)) < 10.0;
   }

   private void houseFacing(float x, float z, float w, float h, float d, int variant, float yaw) {
      int first = this.world.size;
      this.house(0.0F, 0.0F, w, h, d, variant);
      Matrix4 transform = new Matrix4().setToTranslation(x, 0.0F, z).rotate(Vector3.Y, yaw);

      for (int i = first; i < this.world.size; i++) {
         ((ModelInstance)this.world.get(i)).transform.mulLeft(transform);
      }
   }

   private void facade(MeshBuilder g, int column, int row, float ox, float oy, float oz, float rx, float rz, float w, float h) {
      this.kit.cell(g, column, row);
      this.q00.set(ox, oy, oz);
      this.q10.set(ox + rx * w, oy, oz + rz * w);
      this.q11.set(this.q10.x, oy + h, this.q10.z);
      this.q01.set(ox, oy + h, oz);
      g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal.set(-rz, 0.0F, rx));
   }

   private void relief(
      MeshBuilder g,
      int column,
      int row,
      float au,
      float av,
      float bx,
      float y,
      float bz,
      float rx,
      float rz,
      float along,
      float out,
      float w,
      float h,
      float d
   ) {
      float u = this.kit.u(column, au);
      float v = this.kit.v(row, av);
      g.setUVRange(u, v, u, v);
      BoxShapeBuilder.build(
         g,
         bx + rx * along - rz * (out + d * 0.5F),
         y,
         bz + rz * along + rx * (out + d * 0.5F),
         Math.abs(rx) * w + Math.abs(rz) * d,
         h,
         Math.abs(rz) * w + Math.abs(rx) * d
      );
   }

   private void facadeWall(
      MeshBuilder g, long seed, int scheme, int floors, float ox, float oz, float rx, float rz, float width, boolean street, boolean parapet
   ) {
      boolean proud = this.frontWall && !PLAIN_FRONTS;
      this.frontWall = false;
      if (proud && parapet) {
         this.relief(
            g,
            7,
            scheme,
            0.5F,
            0.3F,
            ox,
            this.kit.groundHeight + (floors - 1) * this.kit.floorHeight + this.kit.parapetHeight - 0.14F,
            oz,
            rx,
            rz,
            width * 0.5F,
            0.0F,
            width,
            0.26F,
            0.3F
         );
      }

      int bays = Math.max(1, Math.round(width / this.kit.bayWidth));
      float bay = width / bays;

      for (int b = 0; b < bays; b++) {
         float bx = ox + rx * bay * b;
         float bz = oz + rz * bay * b;
         if (street) {
            this.facade(g, (int)(JourneySimulation.noise(seed + b * 7L) * this.kit.shops), this.kit.shopRow, bx, 0.0F, bz, rx, rz, bay, this.kit.groundHeight);
         } else {
            this.facade(
               g,
               (this.blockStoops ? b != 0 : !(JourneySimulation.noise(seed + b * 5L) < 0.22)) ? 5 : 6,
               scheme,
               bx,
               0.0F,
               bz,
               rx,
               rz,
               bay,
               this.kit.groundHeight
            );
         }

         for (int f = 1; f < floors; f++) {
            double r = JourneySimulation.noise(seed + b * 13L + f * 29L);
            int column = street ? (r < 0.36 ? 0 : (r < 0.52 ? 1 : (r < 0.8 ? 2 : (r < 0.92 ? 3 : 4)))) : (r < 0.24 ? 0 : (r < 0.44 ? 1 : (r < 0.58 ? 3 : 4)));
            this.facade(g, column, scheme, bx, this.kit.groundHeight + (f - 1) * this.kit.floorHeight, bz, rx, rz, bay, this.kit.floorHeight);
            if (proud) {
               float fy = this.kit.groundHeight + (f - 1) * this.kit.floorHeight;
               float glassU = this.avenue ? 0.25F : 0.55F;
               float glassV = this.avenue ? 0.5F : 0.6F;
               if (column == 2) {
                  this.relief(
                     g,
                     this.avenue ? 1 : 4,
                     scheme,
                     this.avenue ? glassU : 0.5F,
                     this.avenue ? glassV : 0.4F,
                     bx,
                     fy + 0.1F,
                     bz,
                     rx,
                     rz,
                     bay * 0.5F,
                     0.0F,
                     bay * 0.66F,
                     0.12F,
                     0.75F
                  );
                  this.relief(g, 1, scheme, glassU, glassV, bx, fy + 1.05F, bz, rx, rz, bay * 0.5F, 0.7F, bay * 0.66F, 0.06F, 0.05F);

                  for (int e = -1; e <= 1; e += 2) {
                     this.relief(g, 1, scheme, glassU, glassV, bx, fy + 1.05F, bz, rx, rz, bay * 0.5F + e * bay * 0.33F, 0.0F, 0.05F, 0.06F, 0.75F);
                     this.relief(g, 1, scheme, glassU, glassV, bx, fy + 0.58F, bz, rx, rz, bay * 0.5F + e * bay * 0.33F, 0.7F, 0.05F, 0.95F, 0.05F);
                  }
               } else if (column == 3 && !this.avenue) {
                  this.relief(g, 3, scheme, 0.74F, 0.63F, bx, fy + this.kit.floorHeight * 0.37F, bz, rx, rz, bay * 0.74F, 0.0F, 0.8F, 0.55F, 0.42F);
               } else if (column == 0 || column == 1) {
                  this.relief(g, 7, scheme, 0.5F, 0.5F, bx, fy + this.kit.floorHeight * 0.3F, bz, rx, rz, bay * 0.5F, 0.0F, bay * 0.6F, 0.09F, 0.14F);
               }
            }
         }

         if (parapet) {
            this.facade(g, 7, scheme, bx, this.kit.groundHeight + (floors - 1) * this.kit.floorHeight, bz, rx, rz, bay, this.kit.parapetHeight);
         }
      }
   }

   private void roofPanel(MeshBuilder g, int column, float x0, float x1, float yLow, float zLow, float yHigh, float zHigh) {
      int pieces = Math.max(1, Math.round(Math.abs(x1 - x0) / this.kit.bayWidth));
      float step = (x1 - x0) / pieces;
      float dz = zHigh - zLow;
      float dy = yHigh - yLow;
      this.qNormal.set(0.0F, Math.abs(dz), dy == 0.0F ? 0.0F : -Math.signum(dz) * Math.abs(dy)).nor();
      if (dz == 0.0F) {
         this.qNormal.set(0.0F, 1.0F, 0.0F);
      }

      for (int k = 0; k < pieces; k++) {
         float a = x0 + step * k;
         float b = a + step;
         this.kit.cell(g, column, this.kit.miscRow);
         if (zLow < zHigh) {
            this.q00.set(b, yLow, zLow);
            this.q10.set(a, yLow, zLow);
            this.q11.set(a, yHigh, zHigh);
            this.q01.set(b, yHigh, zHigh);
         } else {
            this.q00.set(a, yLow, zLow);
            this.q10.set(b, yLow, zLow);
            this.q11.set(b, yHigh, zHigh);
            this.q01.set(a, yHigh, zHigh);
         }

         g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal);
      }
   }

   private void gable(MeshBuilder g, int scheme, float x, float d, float y, float rise, float facing) {
      float u0 = this.kit.u(4, 0.1F);
      float u1 = this.kit.u(4, 0.7F);
      float vTop = this.kit.v(scheme, 0.1F);
      float vBottom = this.kit.v(scheme, 0.6F);
      this.v1.setPos(x, y, facing * d * 0.5F).setNor(facing, 0.0F, 0.0F).setUV(u0, vBottom);
      this.v2.setPos(x, y, -facing * d * 0.5F).setNor(facing, 0.0F, 0.0F).setUV(u1, vBottom);
      this.v3.setPos(x, y + rise, 0.0F).setNor(facing, 0.0F, 0.0F).setUV((u0 + u1) * 0.5F, vTop);
      g.triangle(this.v1, this.v2, this.v3);
   }

   private void cityBlock(float x, float z, float w, float d, int floors, long seed, float yaw, boolean shops) {
      int first = this.world.size;
      int scheme = this.blockScheme >= 0 ? this.blockScheme : (int)(JourneySimulation.noise(seed + 3L) * this.kit.schemes);
      boolean pitched = !this.avenue
         && (floors <= 2 && JourneySimulation.noise(seed + 41L) < 0.72 || floors == 3 && JourneySimulation.noise(seed + 41L) < 0.25);
      float top = this.kit.groundHeight + (floors - 1) * this.kit.floorHeight;
      MeshBuilder g = new MeshBuilder();
      g.begin(25L, 4);
      this.frontWall = true;
      this.facadeWall(g, seed, scheme, floors, w * 0.5F, -d * 0.5F, -1.0F, 0.0F, w, shops, !pitched);
      this.facadeWall(g, seed + 11L, scheme, floors, -w * 0.5F, d * 0.5F, 1.0F, 0.0F, w, false, !pitched);
      this.facadeWall(g, seed + 23L, scheme, floors, -w * 0.5F, -d * 0.5F, 0.0F, 1.0F, d, false, !pitched);
      this.facadeWall(g, seed + 37L, scheme, floors, w * 0.5F, d * 0.5F, 0.0F, -1.0F, d, false, !pitched);
      if (pitched) {
         float rise = 1.5F + (float)JourneySimulation.noise(seed + 53L) * 0.9F;
         float over = 0.55F;
         float drop = over * rise / (d * 0.5F);
         double pick = JourneySimulation.noise(seed + 59L);
         int sheet = pick < 0.4 ? 0 : (pick < 0.58 ? 1 : (pick < 0.83 ? 6 : 7));
         this.roofPanel(g, sheet, -w * 0.5F - over, w * 0.5F + over, top - drop, -d * 0.5F - over, top + rise, 0.0F);
         this.roofPanel(g, sheet, -w * 0.5F - over, w * 0.5F + over, top - drop, d * 0.5F + over, top + rise, 0.0F);
         this.gable(g, scheme, w * 0.5F, d, top, rise, 1.0F);
         this.gable(g, scheme, -w * 0.5F, d, top, rise, -1.0F);
      } else {
         this.roofPanel(
            g,
            this.avenue ? (JourneySimulation.noise(seed + 43L) < 0.6 ? 0 : 1) : 2,
            -w * 0.5F,
            w * 0.5F,
            top + this.kit.parapetHeight - 0.34F,
            -d * 0.5F,
            top + this.kit.parapetHeight - 0.34F,
            d * 0.5F
         );
      }

      Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, g.getNumVertices(), g.getNumIndices(), g.getAttributes());
      g.end(mesh);
      this.builder.begin();
      this.builder.part("block", mesh, 4, this.kit.material);
      Model block = this.builder.end();
      this.buildingModels.add(block);
      this.world.add(new ModelInstance(block));
      if (this.avenue) {
         if (!this.blockBare) {
            this.avenueRoof(w, d, top, floors, seed);
         }
      } else if (!pitched) {
         float roofY = top + this.kit.parapetHeight - 0.34F;
         float tx = (float)(JourneySimulation.noise(seed + 61L) - 0.5) * w * 0.5F;
         float tz = d * 0.18F;
         this.box("8c8c86", tx, roofY + 0.75F, tz, 1.5F, 1.5F, 1.5F);
         this.put(this.world, false, "cylinder", "1b1d1f", tx, roofY + 2.35F, tz, 1.45F, 1.7F, 1.45F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "26282a", tx, roofY + 3.24F, tz, 1.0F, 0.12F, 1.0F, 0.0F, 0.0F, false);
         if (JourneySimulation.noise(seed + 67L) < 0.6) {
            this.box("b9b4a5", -tx * 0.8F, roofY + 1.1F, -d * 0.2F, 2.6F, 2.2F, 3.0F);
         }
      }

      if (shops) {
         for (int k = 0; k < Math.round(w / this.kit.bayWidth); k++) {
            if (JourneySimulation.noise(seed + k * 17L + 71L) < 0.55) {
               String[] cloth = new String[]{"b2372d", "e0b33a", "2f6fae", "3d8a55", "e8e2cf", "c9722a"};
               float ax = -w * 0.5F + (k + 0.5F) * w / Math.round(w / this.kit.bayWidth);
               this.put(
                     this.world,
                     false,
                     "box",
                     cloth[(int)(JourneySimulation.noise(seed + k * 19L) * cloth.length)],
                     ax,
                     this.kit.groundHeight - 0.95F,
                     -d * 0.5F - 0.72F,
                     w / Math.round(w / this.kit.bayWidth) * 0.9F,
                     0.07F,
                     1.55F,
                     0.0F,
                     0.0F,
                     false
                  )
                  .transform
                  .rotate(Vector3.X, -16.0F);
            }
         }
      }

      if (this.blockStoops) {
         float sx = w * 0.5F - w / Math.max(1, Math.round(w / this.kit.bayWidth)) * 0.5F;
         this.box("6f5545", sx, 0.18F, -d * 0.5F - 0.7F, 1.7F, 0.36F, 1.4F);
         this.box("6f5545", sx, 0.09F, -d * 0.5F - 1.6F, 1.7F, 0.18F, 0.42F);

         for (int r : new int[]{-1, 1}) {
            this.box("26282a", sx + r * 0.8F, 0.8F, -d * 0.5F - 0.75F, 0.05F, 0.9F, 0.05F);
            this.box("26282a", sx + r * 0.8F, 0.8F, -d * 0.5F - 1.4F, 0.05F, 0.9F, 0.05F);
            this.box("26282a", sx + r * 0.8F, 1.22F, -d * 0.5F - 1.07F, 0.05F, 0.05F, 0.72F);
         }
      }

      this.blockScheme = -1;
      this.blockStoops = false;
      this.blockBare = false;
      Matrix4 transform = new Matrix4().setToTranslation(x, 0.0F, z).rotate(Vector3.Y, yaw);

      for (int i = first; i < this.world.size; i++) {
         ((ModelInstance)this.world.get(i)).transform.mulLeft(transform);
      }
   }

   private void loadLandmarks() {
      JsonValue data = new JsonReader().parse(Gdx.files.internal("landmarks/landmarks.json"));

      for (JsonValue cell = data.get("cells").child; cell != null; cell = cell.next) {
         this.landmarkCells.put(cell.name, cell.asIntArray());
      }

      this.landmarkAtlas = new Texture(Gdx.files.internal("landmarks/landmarks.png"), true);
      this.landmarkAtlas.setFilter(TextureFilter.MipMapLinearLinear, TextureFilter.Linear);
      this.landmarkMaterial = new Material(
         new Attribute[]{
            ColorAttribute.createDiffuse(1.0F, 1.0F, 1.0F, 1.0F),
            TextureAttribute.createDiffuse(this.landmarkAtlas),
            ColorAttribute.createSpecular(0.09F, 0.1F, 0.1F, 1.0F),
            FloatAttribute.createShininess(28.0F),
            ColorAttribute.createEmissive(0.0F, 0.0F, 0.0F, 1.0F)
         }
      );
      this.landmarkMaterial.id = "journey-window";
   }

   private MeshBuilder lm(float x0, float z0) {
      MeshBuilder g = new MeshBuilder();
      g.begin(25L, 4);
      g.setVertexTransform(this.lmShift.setToTranslation(-x0, 0.0F, -z0));
      return g;
   }

   private void lmEnd(MeshBuilder g, float x0, float z0) {
      Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, g.getNumVertices(), g.getNumIndices(), g.getAttributes());
      g.end(mesh);
      this.builder.begin();
      this.builder.part("landmark", mesh, 4, this.landmarkMaterial);
      Model made = this.builder.end();
      this.buildingModels.add(made);
      ModelInstance placed = new ModelInstance(made);
      placed.transform.setToTranslation(x0, 0.0F, z0);
      this.world.add(placed);
   }

   private void lmCell(MeshBuilder g, String cell) {
      int[] c = this.landmarkCells.get(cell);
      float pad = 0.0029296875F;
      float u0 = c[0] * 0.125F + pad;
      float u1 = (c[0] + c[2]) * 0.125F - pad;
      float v0 = c[1] * 0.125F + pad;
      float v1 = (c[1] + 1) * 0.125F - pad;
      if (this.expressway) {
         g.setUVRange(u1, v0, u0, v1);
      } else {
         g.setUVRange(u0, v0, u1, v1);
      }
   }

   private void lmQuad(MeshBuilder g, String cell, float ox, float oy, float oz, float rx, float rz, float w, float h) {
      this.lmCell(g, cell);
      this.q00.set(ox, oy, oz);
      this.q10.set(ox + rx * w, oy, oz + rz * w);
      this.q11.set(this.q10.x, oy + h, this.q10.z);
      this.q01.set(ox, oy + h, oz);
      g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal.set(-rz, 0.0F, rx));
   }

   private void lmWall(MeshBuilder g, String cell, float ox, float oy, float oz, float rx, float rz, float width, float height, float bay, float floor) {
      int bays = Math.max(1, Math.round(width / bay));
      int floors = Math.max(1, Math.round(height / floor));
      float bw = width / bays;
      float fh = height / floors;

      for (int b = 0; b < bays; b++) {
         for (int f = 0; f < floors; f++) {
            this.lmQuad(g, cell, ox + rx * bw * b, oy + fh * f, oz + rz * bw * b, rx, rz, bw, fh);
         }
      }
   }

   private void lmBlock(MeshBuilder g, String cell, float cx, float cz, float w, float d, float y0, float y1, float bay, float floor, int faces) {
      float h = y1 - y0;
      if ((faces & 1) != 0) {
         this.lmWall(g, cell, cx - w * 0.5F, y0, cz + d * 0.5F, 1.0F, 0.0F, w, h, bay, floor);
      }

      if ((faces & 2) != 0) {
         this.lmWall(g, cell, cx + w * 0.5F, y0, cz - d * 0.5F, -1.0F, 0.0F, w, h, bay, floor);
      }

      if ((faces & 4) != 0) {
         this.lmWall(g, cell, cx + w * 0.5F, y0, cz + d * 0.5F, 0.0F, -1.0F, d, h, bay, floor);
      }

      if ((faces & 8) != 0) {
         this.lmWall(g, cell, cx - w * 0.5F, y0, cz - d * 0.5F, 0.0F, 1.0F, d, h, bay, floor);
      }
   }

   private void lmSlope(MeshBuilder g, String cell, float ox, float oy, float oz, float ax, float ay, float az, float bx, float by, float bz, int na, int nb) {
      this.lmCell(g, cell);
      this.qNormal.set(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx).nor();

      for (int i = 0; i < na; i++) {
         for (int j = 0; j < nb; j++) {
            float a0 = (float)i / na;
            float a1 = (float)(i + 1) / na;
            float b0 = (float)j / nb;
            float b1 = (float)(j + 1) / nb;
            this.q00.set(ox + ax * a0 + bx * b0, oy + ay * a0 + by * b0, oz + az * a0 + bz * b0);
            this.q10.set(ox + ax * a1 + bx * b0, oy + ay * a1 + by * b0, oz + az * a1 + bz * b0);
            this.q11.set(ox + ax * a1 + bx * b1, oy + ay * a1 + by * b1, oz + az * a1 + bz * b1);
            this.q01.set(ox + ax * a0 + bx * b1, oy + ay * a0 + by * b1, oz + az * a0 + bz * b1);
            g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal);
         }
      }
   }

   private void lmFlat(MeshBuilder g, String cell, float cx, float cz, float w, float d, float y, int nx, int nz) {
      this.lmSlope(g, cell, cx - w * 0.5F, y, cz + d * 0.5F, w, 0.0F, 0.0F, 0.0F, 0.0F, -d, nx, nz);
   }

   private void lmBox(MeshBuilder g, String cell, float x, float y, float z, float w, float h, float d) {
      int[] c = this.landmarkCells.get(cell);
      float u = (c[0] + 0.5F) * 0.125F;
      float v = (c[1] + 0.5F) * 0.125F;
      g.setUVRange(u, v, u, v);
      BoxShapeBuilder.build(g, x, y, z, w, h, d);
   }

   private boolean gapAt(JourneySimulation.Chunk c, float z, float margin, int side) {
      if (c.terrain != JourneySimulation.Terrain.TUNNEL) {
         float from = this.streetFrom(c);
         return !Float.isNaN(from) && z > from - 10.0F && z < from + 60.0F + 12.0F;
      } else {
         int kind = this.expressway ? this.simulation.interchange(c) : 0;
         if (kind == 1) {
            return Math.abs(z - (float)c.length * 0.5F) < Math.max(margin, 16.0F);
         } else {
            return kind == 2 ? z > (side > 0 ? 12 : 22) && z < (float)JourneySimulation.turnEnd() + (side > 0 ? 30 : 22) : Math.abs(z - 60.0F) < margin;
         }
      }
   }

   private void climbAt(JourneySimulation.Chunk c) {
      float len = (float)c.length;
      float mid = len * 0.5F;
      float a = len * 0.08F;
      float b = len * 0.92F;
      float open = 11.0F;
      String road = this.simulation.profile().roadColor;

      for (int side = -1; side <= 1; side += 2) {
         this.box("d4d6cf", side * 11.8F, 0.66F, mid, 0.36F, 1.0F, b - a);
      }

      this.box("b3b1a6", 0.0F, -0.5F, mid, 24.1F, 0.9F, b - a);

      for (int side = -1; side <= 1; side += 2) {
         for (int e = -1; e <= 1; e += 2) {
            float z0 = e < 0 ? a : mid + open;
            float z1 = e < 0 ? mid - open : b;
            this.box("a9a79c", side * 11.85F, -7.6F, (z0 + z1) * 0.5F, 0.5F, 13.2F, z1 - z0);
         }
      }

      for (int e = -1; e <= 1; e += 2) {
         this.box("a9a79c", 0.0F, -7.6F, mid + e * open, 24.0F, 13.2F, 0.8F);
      }

      for (int k = -1; k <= 1; k++) {
         this.box("a9a79c", k * 7.5F, -7.6F, mid, 1.4F, 13.2F, 1.4F);
      }

      this.surfaceBox("asphalt", road, 0.0F, 0.04F, mid, 354.0F, 0.12F, 13.0F);

      for (int k = -20; k <= 20; k++) {
         if (Math.abs(k) > 1) {
            this.box("dedcc4", k * 8.6F, 0.11F, mid, 3.0F, 0.02F, 0.14F);
         }
      }

      for (int e = -1; e <= 1; e += 2) {
         for (int side = -1; side <= 1; side += 2) {
            this.box("b9baa9", side * 95, 0.2F, mid + e * 6.7F, 164.0F, 0.3F, 0.26F);
         }
      }
   }

   private void traceTurn(JourneySimulation.Chunk c) {
      int n = (int)(c.length * 2.0) + 1;
      this.turnLine = new float[n * 3];
      double x = 0.0;
      double z = 0.0;
      double h = 0.0;

      for (int i = 0; i < n; i++) {
         this.turnLine[i * 3] = (float)x;
         this.turnLine[i * 3 + 1] = (float)z;
         this.turnLine[i * 3 + 2] = (float)h;
         double k = this.simulation.curvature(c, c.start + i * 0.5 + 0.25);
         double mid = h + k * 0.25;
         x += Math.sin(mid) * 0.5;
         z += Math.cos(mid) * 0.5;
         h += k * 0.5;
      }
   }

   private void replan(int mark, JourneySimulation.Chunk c) {
      int samples = this.turnLine.length / 3;

      for (int n = mark; n < this.world.size; n++) {
         ModelInstance it = (ModelInstance)this.world.get(n);
         it.transform.getTranslation(this.q00);
         int best = 0;
         float nearest = Float.MAX_VALUE;

         for (int i = 0; i < samples; i++) {
            float dx = this.q00.x - this.turnLine[i * 3];
            float dz = this.q00.z - this.turnLine[i * 3 + 1];
            float dd = dx * dx + dz * dz;
            if (dd < nearest) {
               nearest = dd;
               best = i;
            }
         }

         float h = this.turnLine[best * 3 + 2];
         float sn = MathUtils.sin(h);
         float cs = MathUtils.cos(h);
         float dx = this.q00.x - this.turnLine[best * 3];
         float dz = this.q00.z - this.turnLine[best * 3 + 1];
         float along = dx * sn + dz * cs;
         float across = dx * cs - dz * sn;
         float bend = (float)this.simulation.curvature(c, c.start + best * 0.5);
         float draw = 1.0F / Math.max(0.15F, 1.0F - bend * across);
         this.planTurn.idt();
         this.planTurn.val[0] = cs;
         this.planTurn.val[8] = -sn;
         this.planTurn.val[2] = sn * draw;
         this.planTurn.val[10] = cs * draw;
         this.planPart.set(it.transform);
         this.planPart.val[12] = 0.0F;
         this.planPart.val[13] = 0.0F;
         this.planPart.val[14] = 0.0F;
         it.transform.set(this.planTurn).mul(this.planPart);
         it.transform.val[12] = across;
         it.transform.val[13] = this.q00.y;
         it.transform.val[14] = best * 0.5F + along * draw;
      }
   }

   private void planBox(String shape, String color, float x, float y, float z, float w, float h, float d) {
      int nx = Math.max(1, (int)Math.ceil(w / 3.2F));
      int nz = Math.max(1, (int)Math.ceil(d / 3.2F));
      float pw = w / nx;
      float pd = d / nz;

      for (int i = 0; i < nx; i++) {
         for (int j = 0; j < nz; j++) {
            this.put(
               this.world,
               false,
               shape,
               color,
               x - w * 0.5F + (i + 0.5F) * pw,
               y,
               z - d * 0.5F + (j + 0.5F) * pd,
               pw * (nx > 1 ? 1.05F : 1.0F),
               h,
               pd * (nz > 1 ? 1.05F : 1.0F),
               0.0F,
               0.0F,
               false
            );
         }
      }
   }

   private void turnAt(JourneySimulation.Chunk c) {
      this.traceTurn(c);
      String road = this.simulation.profile().roadColor;
      float from = 40.0F;
      float far = from + 112.0F;
      int mark = this.world.size;
      this.planBox("asphalt", road, 0.0F, 0.02F, (from + far) * 0.5F, 22.6F, 0.18F, far - from);
      this.planBox("box", "b9baa9", 0.0F, 0.2F, (from + 62.0F + far) * 0.5F, 0.9F, 0.34F, far - from - 62.0F);

      for (int side = -1; side <= 1; side += 2) {
         this.planBox("box", "b9baa9", side * 11.4800005F, 0.2F, (from + 60.0F + far) * 0.5F, 0.26F, 0.36F, far - from - 60.0F);
         this.planBox("paving", "c5c4b0", side * 13.1F, 0.12F, (from + 60.0F + far) * 0.5F, 2.8F, 0.28F, far - from - 60.0F);

         for (float z = from + 62.0F; z < far - 4.0F; z += 8.0F) {
            for (int lane = 1; lane <= 2; lane++) {
               this.put(this.world, false, "box", "dedcc4", side * lane * 3.6F, 0.125F, z, 0.12F, 0.02F, 3.0F, 0.0F, 0.0F, false);
            }
         }

         for (float z = from + 70.0F; z < far - 8.0F; z += 22.0F) {
            this.lamp(side * 13.700001F, z);
         }
      }

      this.planBox("box", "dedcc4", -5.6F, 0.125F, from + 60.5F, 10.4F, 0.02F, 0.5F);

      for (int side = -1; side <= 1; side += 2) {
         this.box("3a3d40", side * 12.2F, 2.6F, from + 59.5F, 0.18F, 5.2F, 0.18F);
         this.box("1b1d20", side * 12.2F, 5.0F, from + 59.5F, 0.5F, 1.3F, 0.4F);
         this.put(this.world, false, "sphere", "e2463c", side * 12.2F, 5.35F, from + 59.75F, 0.26F, 0.26F, 0.26F, 0.0F, 0.0F, true);
      }

      for (int k = 0; k < 3; k++) {
         for (int side = -1; side <= 1; side += 2) {
            float z = from + 70.0F + k * 14.5F;
            float x = side * 21.8F;
            if (this.kit != null) {
               this.cityBlock(
                  x,
                  z,
                  11.0F,
                  10.0F,
                  2 + (int)(JourneySimulation.noise(c.seed + k * 7 + side) * 3.0),
                  c.seed + k * 31 + side * 5,
                  side < 0 ? 90.0F : -90.0F,
                  k == 0
               );
            } else {
               this.box("c9b98a", x, 3.0F, z, 10.0F, 6.0F, 11.0F);
            }

            if (this.avenue) {
               this.tree(side * 14.700001F, z + 7.0F, 0.7F, false, c.seed + k * 3 + side);
            } else {
               this.palm(side * 14.700001F, z + 7.0F, c.seed + k * 3 + side);
            }
         }
      }

      for (int k = 0; k < 5; k++) {
         float zx = 22.0F + k * 15.5F;
         float xx = -21.8F;
         if (this.kit != null) {
            this.cityBlock(xx, zx, 11.0F, 10.0F, 2 + (int)(JourneySimulation.noise(c.seed + k * 13 + 3L) * 3.0), c.seed + k * 53 + 9L, 90.0F, k % 2 == 0);
         } else {
            this.box("c9b98a", xx, 3.0F, zx, 10.0F, 6.0F, 11.0F);
         }

         if (k % 2 == 1) {
            if (this.avenue) {
               this.tree(-14.700001F, zx + 7.5F, 0.7F, false, c.seed + k * 9);
            } else {
               this.palm(-14.700001F, zx + 7.5F, c.seed + k * 9);
            }
         }
      }

      this.planBox("paving", "c5c4b0", -13.1F, 0.12F, (22.0F + from + 60.0F) * 0.5F, 2.8F, 0.28F, from + 38.0F);
      this.planBox("box", this.avenue ? "5f7f4a" : "7f9450", 0.0F, 3.0F, far + 9.0F, 52.0F, 6.0F, 22.0F);
      this.planBox("asphalt", road, 0.0F, 6.15F, far + 9.0F, 52.0F, 0.3F, 9.4F);

      for (int e = -1; e <= 1; e += 2) {
         this.planBox("box", "d4d6cf", 0.0F, 6.8F, far + 9.0F + e * 4.6F, 52.0F, 1.0F, 0.4F);
      }

      this.planBox("box", this.avenue ? "978d7b" : "b9b6aa", 0.0F, 3.2F, far - 2.6F, 26.0F, 6.4F, 1.2F);

      for (int side = -1; side <= 1; side += 2) {
         this.planBox("box", "15171a", side * 5.8F, 2.4F, far + 1.2F, 9.6F, 4.8F, 8.0F);
         this.box("8a9096", side * 5.8F, 5.05F, far - 3.3F, 9.9F, 0.5F, 0.3F);
      }

      this.replan(mark, c);
      float last = (float)JourneySimulation.turnEnd();
      float reach = 33.32F;

      for (float zxx = from - 2.0F; zxx < last + 2.0F; zxx++) {
         this.put(
            this.world,
            false,
            "grass",
            this.avenue ? "4f7743" : "6b805d",
            (11.8F + reach) * 0.5F,
            0.03F,
            zxx,
            reach - 11.3F - 0.5F,
            0.14F,
            1.7F,
            0.0F,
            0.0F,
            false
         );
      }

      for (int k = 0; k < 5; k++) {
         float zxx = from + 6.0F + k * 11.5F;
         if (this.avenue) {
            this.tree(16.8F, zxx, 0.75F, k % 2 == 0, c.seed + k * 17);
         } else {
            this.palm(16.8F, zxx, c.seed + k * 17);
         }
      }

      float gz = from - 16.0F;
      this.box("6d7375", 12.2F, 4.0F, gz, 0.3F, 8.0F, 0.3F);
      this.box("6d7375", 0.9F, 4.0F, gz, 0.3F, 8.0F, 0.3F);
      this.box("6d7375", 6.55F, 7.9F, gz, 10.7F, 0.35F, 0.35F);
      MeshBuilder g = this.lm(6.0F, gz);
      this.lmBox(g, "cladding", 6.0F, 6.7F, gz, 8.4F, 4.3F, 0.24F);
      this.lmQuad(g, "turn_right", 10.0F, 4.7F, gz - 0.14F, -1.0F, 0.0F, 8.0F, 4.0F);
      this.lmEnd(g, 6.0F, gz);
   }

   private float streetFrom(JourneySimulation.Chunk c) {
      if (!this.expressway) {
         return Float.NaN;
      } else {
         double from = this.simulation.streetFrom(c);
         return Double.isNaN(from) ? Float.NaN : (float)(from - c.start);
      }
   }

   private void streetTurnAt(JourneySimulation.Chunk c) {
      float from = this.streetFrom(c);
      float len = 60.0F;
      int sign = JourneySimulation.streetSide(c);

      for (float z = from - 8.0F; z < from + len + 10.0F; z++) {
         this.put(this.world, false, "grass", this.avenue ? "4f7743" : "6b805d", sign * 18.8F, 0.03F, z, 13.0F, 0.14F, 1.7F, 0.0F, 0.0F, false);
         this.put(this.world, false, "grass", this.avenue ? "4f7743" : "6b805d", -sign * 15.8F, 0.03F, z, 7.0F, 0.14F, 1.7F, 0.0F, 0.0F, false);
      }

      for (int k = 0; k < 6; k++) {
         float z = from - 4.0F + k * 13.5F;
         if (this.avenue) {
            this.tree(sign * 16.8F, z, 0.75F, k % 2 == 0, c.seed + k * 17);
            this.tree(-sign * 15.3F, z + 6.0F, 0.7F, false, c.seed + k * 23);
         } else {
            this.palm(sign * 16.8F, z, c.seed + k * 17);
            this.palm(-sign * 15.3F, z + 6.0F, c.seed + k * 23);
         }
      }
   }

   private boolean fork(JourneySimulation.Chunk c) {
      if (this.expressway && c.id >= 1 && c.terrain == JourneySimulation.Terrain.TOWN) {
         int lap = Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP);
         return (lap == 2 || lap == 10) && this.simulation.bend(c) > 0.0;
      } else {
         return false;
      }
   }

   private boolean forkBefore(JourneySimulation.Chunk c) {
      return this.expressway && c.id > 1 && this.fork(this.simulation.chunkAt(c.start - 1.0));
   }

   private float[] forkTable(JourneySimulation.Chunk c) {
      float[] known = this.forkTables.get(c.id);
      if (known != null) {
         return known;
      } else {
         if (this.forkTables.size() > 8) {
            this.forkTables.clear();
         }

         int n = (int)((c.length - 80.0 + 96.0) / 2.0) + 1;
         int atEnd = (int)((c.length - 80.0) / 2.0);
         float[] t = new float[n];
         double slope = 0.0;
         double away = 0.0;

         for (int i = 1; i < n; i++) {
            double s0 = c.start + 80.0 + i * 2 - 1.0;
            slope += this.simulation.curvature(s0) * 2.0;
            away += slope * 2.0;
            t[i] = (float)Math.max(0.0, away);
         }

         float gain = Math.max(1.25F, 14.0F / Math.max(0.5F, t[Math.min(n - 1, atEnd)]));

         for (int i = 0; i < n; i++) {
            t[i] *= gain;
         }

         for (int i = 1; i < n; i++) {
            t[i] = Math.max(t[i], t[i - 1] + 0.02F);
         }

         this.forkTables.put(c.id, t);
         return t;
      }
   }

   private float forkClear(JourneySimulation.Chunk c) {
      float[] t = this.forkTable(c);

      for (int i = 0; i < t.length; i++) {
         if (t[i] > 10.8F) {
            return 80.0F + i * 2;
         }
      }

      return 80.0F + (t.length - 1) * 2;
   }

   private float forkShift(double s) {
      JourneySimulation.Chunk c = this.simulation.chunkAt(s);

      for (int back = 0; back < 6; back++) {
         if (this.fork(c)) {
            float[] t = this.forkTable(c);
            double from = c.start + 80.0;
            double end = from + (t.length - 1) * 2;
            if (s <= from) {
               return 0.0F;
            }

            if (s > end - 5.0) {
               return s < end + 700.0 ? -1.0F : 0.0F;
            }

            float f = (float)((s - from) / 2.0);
            int i = Math.min(t.length - 2, (int)f);
            this.forkTurn = (float)Math.toDegrees(Math.atan(-(t[i + 1] - t[i]) / 2.0F));
            return t[i] + (t[i + 1] - t[i]) * (f - i);
         }

         if (c.id <= 1) {
            return 0.0F;
         }

         c = this.simulation.chunkAt(c.start - 1.0);
      }

      return 0.0F;
   }

   private void forkAt(JourneySimulation.Chunk c) {
      float[] t = this.forkTable(c);
      String road = this.simulation.profile().roadColor;
      String city = this.avenue ? "nyc" : "lagos";
      int last = t.length - 1;
      boolean nose = false;

      for (int i = 0; i + 2 <= last - 4; i += 2) {
         float z = 80.0F + i * 2 + 2.0F;
         float shift = (t[i] + t[i + 2]) * 0.5F;
         float x = -(7.55F + shift);
         float yaw = (float)Math.toDegrees(Math.atan(-(t[i + 2] - t[i]) / 4.0F));
         this.put(this.world, false, "asphalt", road, x, 0.03F, z, 7.5F, 0.18F, 4.5F, yaw, 0.0F, false);
         if (i % 6 == 0) {
            this.put(this.world, false, "box", "dedcc4", x, 0.125F, z, 0.12F, 0.02F, 2.4F, yaw, 0.0F, false);
         }

         this.put(this.world, false, "box", "b9baa9", x - 3.9F, 0.16F, z, 0.26F, 0.3F, 4.4F, yaw, 0.0F, false);
         if (shift > 3.0F) {
            this.put(this.world, false, "box", "9aa0a2", x - 4.5F, 0.75F, z, 0.08F, 0.3F, 4.4F, yaw, 0.0F, false);
         }

         if (shift > 3.0F && i % 4 == 0) {
            this.box("8a9096", x - 4.5F, 0.4F, z, 0.1F, 0.8F, 0.1F);
         }

         if (shift > 10.8F) {
            this.put(this.world, false, "box", "b9baa9", x + 3.9F, 0.16F, z, 0.26F, 0.3F, 4.4F, yaw, 0.0F, false);
            float gap = shift - 10.9F;
            if (gap > 0.3F) {
               this.surfaceBox("grass", "6b805d", -14.3F - gap * 0.5F, 0.04F, z, gap, 0.1F, 4.2F);
            }

            if (!nose) {
               nose = true;
               this.box("1b1d20", -14.6F, 1.3F, z + 1.0F, 0.9F, 1.4F, 0.12F);

               for (int k = -1; k <= 1; k++) {
                  this.box("f2c230", -14.6F + k * 0.28F, 1.3F, z + 0.93F, 0.14F, 1.2F, 0.04F);
               }

               this.box("8a9096", -14.6F, 0.35F, z + 1.0F, 0.1F, 0.7F, 0.1F);

               for (int k = -1; k <= 1; k += 2) {
                  this.put(this.world, false, "cylinder", "e57b25", -14.6F + k * 0.8F, 0.4F, z - 0.6F, 0.3F, 0.8F, 0.3F, 0.0F, 0.0F, false);
               }
            }

            if (gap > 5.0F && i % 10 == 0) {
               if (this.avenue) {
                  this.tree(-14.3F - gap * 0.5F, z, 0.72F, false, c.seed + i);
               } else {
                  this.palm(-14.3F - gap * 0.5F, z, c.seed + i);
               }
            }
         }

         if (i % 12 == 6) {
            this.lamp(x - 5.2F, z);
         }
      }

      int e = last - 6;
      float ze = 80.0F + e * 2;
      float xe = -(7.55F + t[e]);
      float turn = (float)Math.atan(-(t[e] - t[e - 2]) / 4.0F);
      float cs = MathUtils.cos(turn);
      float sn = MathUtils.sin(turn);
      float deg = turn * (180.0F / (float)Math.PI);
      float[][] parts = new float[][]{
         {0.0F, 3.0F, 13.0F, 46.0F, 6.0F, 22.0F},
         {0.0F, 6.15F, 13.0F, 46.0F, 0.3F, 9.4F},
         {0.0F, 6.8F, 8.4F, 46.0F, 1.0F, 0.4F},
         {0.0F, 6.8F, 17.6F, 46.0F, 1.0F, 0.4F},
         {0.0F, 3.2F, 1.4F, 20.0F, 6.4F, 1.2F},
         {0.0F, 2.4F, 5.2F, 8.8F, 4.8F, 11.0F},
         {0.0F, 5.05F, -0.35F, 9.8F, 0.5F, 0.3F},
         {-4.9F, 2.5F, -0.35F, 0.5F, 5.0F, 0.3F},
         {4.9F, 2.5F, -0.35F, 0.5F, 5.0F, 0.3F}
      };
      String[] paint = new String[]{
         this.avenue ? "5f7f4a" : "7f9450", road, "d4d6cf", "d4d6cf", this.avenue ? "978d7b" : "b9b6aa", "15171a", "8a9096", "8a9096", "8a9096"
      };

      for (int k = 0; k < parts.length; k++) {
         float[] q = parts[k];
         this.put(
            this.world,
            false,
            k == 1 ? "asphalt" : "box",
            paint[k],
            xe + q[0] * cs + q[2] * sn,
            q[1],
            ze - q[0] * sn + q[2] * cs,
            q[3],
            q[4],
            q[5],
            deg,
            0.0F,
            false
         );
      }

      for (int k = -1; k <= 1; k++) {
         float a = k * 15;
         float b = 13.0F;
         this.box("8a9096", xe + a * cs + b * sn + 4.9F * sn, 9.6F, ze - a * sn + b * cs + 4.9F * cs, 0.14F, 6.0F, 0.14F);
         this.put(
            this.world, false, "sphere", "f1d49b", xe + a * cs + (b + 4.5F) * sn, 12.5F, ze - a * sn + (b + 4.5F) * cs, 0.7F, 0.24F, 0.7F, 0.0F, 0.0F, true
         );
      }

      for (int k = 0; k < 6; k++) {
         float a = (k < 3 ? -1 : 1) * (8.0F + k % 3 * 5.5F);
         float b = -1.5F;
         if (this.avenue) {
            this.tree(xe + a * cs + b * sn, ze - a * sn + b * cs, 0.8F, k % 2 == 0, c.seed + k * 11);
         } else {
            this.palm(xe + a * cs + b * sn, ze - a * sn + b * cs, c.seed + k * 11);
         }
      }

      float gz = 77.0F;
      this.box("6d7375", 12.2F, 4.0F, gz, 0.3F, 8.0F, 0.3F);
      this.box("6d7375", 0.9F, 4.0F, gz, 0.3F, 8.0F, 0.3F);
      this.box("6d7375", 6.55F, 7.9F, gz, 10.7F, 0.35F, 0.35F);
      this.box("6d7375", 6.55F, 5.4F, gz, 10.7F, 0.2F, 0.2F);
      MeshBuilder g = this.lm(6.0F, gz);
      this.lmBox(g, "cladding", 6.0F, 6.7F, gz, 8.4F, 4.3F, 0.24F);
      this.lmQuad(g, "fork_" + city, 10.0F, 4.7F, gz - 0.14F, -1.0F, 0.0F, 8.0F, 4.0F);
      this.lmEnd(g, 6.0F, gz);
   }

   private boolean stadium(JourneySimulation.Chunk c) {
      return this.expressway && c.terrain == JourneySimulation.Terrain.COUNTRY && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 15;
   }

   private float stadiumZ(JourneySimulation.Chunk c) {
      return (float)c.length * 0.55F;
   }

   private void stadiumAt(float zc, long seed, int visit) {
      String city = this.avenue ? "nyc" : "lagos";
      String name = "stadium_" + city;
      String metal = "8a9096";
      this.surfaceBox("paving", "b9b39c", -27.5F, 0.05F, zc, 23.0F, 0.12F, 112.0F);
      this.box("86a070", -68.0F, 0.03F, zc, 52.0F, 0.1F, 78.0F);

      for (int k = 0; k < 8; k++) {
         this.surfaceBox("grass", k % 2 == 0 ? "3f8a3f" : "4a9a48", -68.0F, 0.06F, zc - 34.0F + (k + 0.5F) * 8.5F, 44.0F, 0.12F, 8.5F);
      }

      float y = 0.135F;

      for (int e = -1; e <= 1; e += 2) {
         this.box("dedcc4", -68.0F + e * 22.0F, y, zc, 0.18F, 0.02F, 68.0F);
         this.box("dedcc4", -68.0F, y, zc + e * 34.0F, 44.0F, 0.02F, 0.18F);
         this.box("dedcc4", -68.0F, y, zc + e * 23.0F, 26.0F, 0.02F, 0.18F);
         this.box("dedcc4", -68.0F, y, zc + e * 30.0F, 12.0F, 0.02F, 0.18F);

         for (int f = -1; f <= 1; f += 2) {
            this.box("dedcc4", -68.0F + f * 13, y, zc + e * 28.5F, 0.18F, 0.02F, 11.0F);
            this.box("dedcc4", -68.0F + f * 6, y, zc + e * 32.0F, 0.18F, 0.02F, 4.0F);
         }

         this.put(this.world, false, "cylinder", "dedcc4", -68.0F, y, zc + e * 26.5F, 0.4F, 0.02F, 0.4F, 0.0F, 0.0F, false);
         float gz = zc + e * 34.0F;

         for (int f = -1; f <= 1; f += 2) {
            this.put(this.world, false, "cylinder", "f4f4f0", -68.0F + f * 2.45F, 1.0F, gz, 0.14F, 1.95F, 0.14F, 0.0F, 0.0F, false);
            this.segment(this.world, false, "cylinder", "e2e2de", -68.0F + f * 2.45F, 1.95F, gz, -68.0F + f * 2.45F, 0.1F, gz + e * 1.5F, 0.06F);
         }

         this.box("f4f4f0", -68.0F, 1.97F, gz, 5.05F, 0.14F, 0.14F);
         this.box("e2e2de", -68.0F, 0.12F, gz + e * 1.5F, 4.9F, 0.06F, 0.06F);

         for (int n = -2; n <= 2; n++) {
            this.segment(this.world, false, "cylinder", "e2e2de", -68.0F + n * 1.2F, 1.95F, gz, -68.0F + n * 1.2F, 0.1F, gz + e * 1.5F, 0.03F);
         }

         this.box("2b3a4a", -91.5F, 0.8F, zc + e * 9, 1.3F, 1.3F, 5.4F);
         this.box("d9dcd8", -91.3F, 1.55F, zc + e * 9, 1.9F, 0.12F, 5.8F);
      }

      this.box("dedcc4", -68.0F, y, zc, 44.0F, 0.02F, 0.18F);
      this.put(this.world, false, "cylinder", "dedcc4", -68.0F, y, zc, 0.5F, 0.02F, 0.5F, 0.0F, 0.0F, false);

      for (int k = 0; k < 24; k++) {
         float a = k * 15 + 7.5F;
         this.put(
            this.world, false, "box", "dedcc4", -68.0F + MathUtils.sinDeg(a) * 6.0F, y, zc + MathUtils.cosDeg(a) * 6.0F, 1.62F, 0.02F, 0.18F, a, 0.0F, false
         );
      }

      MeshBuilder g = this.lm(-68.0F, zc);
      float mx = -94.0F;
      float len = 76.0F;
      this.lmWall(g, "concrete", mx, 0.0F, zc + len * 0.5F, 0.0F, -1.0F, len, 1.6F, 8.0F, 1.6F);
      this.lmSlope(g, "crowd_home", mx, 1.6F, zc + len * 0.5F, 0.0F, 0.0F, -len * 0.72F, -16.0F, 13.4F, 0.0F, 9, 3);
      this.lmSlope(g, "crowd_mixed", mx, 1.6F, zc + len * 0.5F - len * 0.72F, 0.0F, 0.0F, -len * 0.28F, -16.0F, 13.4F, 0.0F, 4, 3);
      this.lmWall(g, "concrete", mx, 0.0F, zc - len * 0.5F, -1.0F, 0.0F, 16.0F, 15.0F, 8.0F, 7.5F);
      this.lmWall(g, "concrete", mx - 16.0F, 0.0F, zc + len * 0.5F, 1.0F, 0.0F, 16.0F, 15.0F, 8.0F, 7.5F);
      this.lmFlat(g, "roof_white", mx - 9.5F, zc, 23.0F, len + 2.0F, 19.5F, 2, 8);
      this.lmBox(g, "cladding", mx + 1.8F, 19.1F, zc, 0.5F, 0.9F, len + 2.0F);

      for (int k = -2; k <= 2; k++) {
         this.lmBox(g, "concrete", mx - 16.5F, 9.75F, zc + k * 19, 1.0F, 19.5F, 1.0F);
         this.lmBox(g, "cladding", mx - 7.5F, 18.7F, zc + k * 19, 19.0F, 0.5F, 0.5F);
      }

      this.lmQuad(g, name, mx + 2.1F, 20.0F, zc + 8.0F, 0.0F, -1.0F, 16.0F, 8.0F);
      this.lmBox(g, "cladding", mx + 1.9F, 24.0F, zc, 0.3F, 8.4F, 16.6F);
      float ex = -46.0F;
      float ez = 38.0F;
      this.lmSlope(g, "crowd_away", ex, 1.5F, zc + ez, -44.0F, 0.0F, 0.0F, 0.0F, 8.0F, 12.0F, 7, 2);
      this.lmWall(g, "concrete", ex, 0.0F, zc + ez, -1.0F, 0.0F, 44.0F, 1.5F, 5.5F, 1.5F);
      this.lmWall(g, "concrete", ex - 44.0F, 0.0F, zc + ez + 12.0F, 1.0F, 0.0F, 44.0F, 9.5F, 5.5F, 4.75F);
      this.lmSlope(g, "crowd_mixed", ex - 44.0F, 1.5F, zc - ez, 44.0F, 0.0F, 0.0F, 0.0F, 8.0F, -12.0F, 7, 2);
      this.lmWall(g, "concrete", ex - 44.0F, 0.0F, zc - ez, 1.0F, 0.0F, 44.0F, 1.5F, 5.5F, 1.5F);
      this.lmWall(g, "concrete", ex, 0.0F, zc - ez - 12.0F, -1.0F, 0.0F, 44.0F, 9.5F, 5.5F, 4.75F);
      if (this.match == null) {
         this.lmQuad(g, name, -61.0F, 2.2F, zc - ez - 12.07F, -1.0F, 0.0F, 14.0F, 7.0F);
      } else {
         this.lmQuad(g, name, -63.5F, 3.6F, zc - ez - 12.07F, -1.0F, 0.0F, 9.0F, 4.5F);
      }

      this.lmBox(g, "cladding", -68.0F, 14.2F, zc + ez + 12.4F, 16.8F, 8.8F, 0.5F);
      if (this.match == null) {
         this.lmQuad(g, visit % 2 == 0 ? "score_a" : "score_b", -60.0F, 10.2F, zc + ez + 12.1F, -1.0F, 0.0F, 16.0F, 8.0F);
      }

      for (int e = -1; e <= 1; e += 2) {
         this.lmBox(g, "cladding", -68.0F + e * 6, 5.0F, zc + ez + 12.4F, 0.6F, 10.0F, 0.6F);
      }

      float tx = -44.0F;
      this.lmSlope(g, "crowd_thin", tx, 1.2F, zc - 30.0F, 0.0F, 0.0F, 60.0F, 5.0F, 2.4F, 0.0F, 8, 1);
      this.lmWall(g, "concrete", tx + 5.0F, 0.0F, zc + 30.0F, 0.0F, -1.0F, 60.0F, 3.6F, 6.0F, 3.6F);
      this.lmQuad(g, name, tx + 5.07F, 0.1F, zc + 3.5F, 0.0F, -1.0F, 7.0F, 3.5F);
      this.lmWall(g, "hoarding", -92.6F, 0.15F, zc + 34.0F, 0.0F, -1.0F, 68.0F, 0.9F, 4.25F, 0.9F);
      this.lmWall(g, "hoarding", -50.0F, 0.15F, zc + 34.0F + 2.6F, -1.0F, 0.0F, 36.0F, 0.9F, 4.5F, 0.9F);
      this.lmWall(g, "hoarding", -86.0F, 0.15F, zc - 34.0F - 2.6F, 1.0F, 0.0F, 36.0F, 0.9F, 4.5F, 0.9F);
      this.lmEnd(g, -68.0F, zc);

      for (int a = -1; a <= 1; a += 2) {
         for (int b = -1; b <= 1; b += 2) {
            float fx = a > 0 ? -40.0F : -114.0F;
            float fz = zc + b * 47.0F;
            float turn = (float)Math.toDegrees(Math.atan2(-68.0F - fx, zc - fz));
            this.box(metal, fx, 15.0F, fz, 0.55F, 30.0F, 0.55F);
            this.box("5d6264", fx, 0.6F, fz, 1.6F, 1.2F, 1.6F);
            this.put(this.world, false, "box", "2b2e33", fx, 31.0F, fz, 5.2F, 3.2F, 0.5F, turn, 0.0F, false);

            for (int i = -2; i <= 2; i++) {
               for (int j = -1; j <= 1; j++) {
                  this.put(
                     this.world,
                     false,
                     "sphere",
                     "fff6d8",
                     fx + MathUtils.cosDeg(turn) * i * 0.95F + MathUtils.sinDeg(turn) * 0.3F,
                     31.0F + j * 0.95F,
                     fz - MathUtils.sinDeg(turn) * i * 0.95F + MathUtils.cosDeg(turn) * 0.3F,
                     0.6F,
                     0.6F,
                     0.3F,
                     turn,
                     0.0F,
                     true
                  );
               }
            }
         }
      }

      for (float fz = zc - 54.0F; fz <= zc + 54.0F; fz += 3.0F) {
         if (Math.abs(fz - zc) > 7.0F) {
            this.box(metal, -17.2F, 0.9F, fz, 0.07F, 1.6F, 0.07F);
         }
      }

      for (int e = -1; e <= 1; e += 2) {
         this.box(metal, -17.2F, 1.6F, zc + e * 30.5F, 0.06F, 0.06F, 47.0F);
         this.box(metal, -17.2F, 0.5F, zc + e * 30.5F, 0.05F, 0.05F, 47.0F);
      }

      String trim = this.avenue ? "1c2c5c" : "1f6a48";

      for (int k = -1; k <= 1; k++) {
         this.box("e8e6de", -19.5F, 1.3F, zc + k * 4.4F, 2.2F, 2.6F, 2.0F);
         this.box(trim, -19.5F, 2.75F, zc + k * 4.4F, 2.6F, 0.3F, 2.4F);
         this.put(this.world, false, "glass", "9fc4d6", -18.38F, 1.5F, zc + k * 4.4F, 0.06F, 0.8F, 1.2F, 0.0F, 0.0F, false);
      }

      for (int k = 0; k < 8; k++) {
         float tz = zc - 49.0F + k * 14;
         if (!(Math.abs(tz - zc) < 9.0F)) {
            this.surfaceBox("grass", "6b805d", -25.0F, 0.12F, tz, 2.6F, 0.06F, 2.6F);
            this.tree(-25.0F, tz, 0.8F, false, seed + k * 13);
         }
      }

      for (int kx = -2; kx <= 2; kx++) {
         this.box(metal, -31.0F, 3.6F, zc + kx * 11, 0.09F, 7.0F, 0.09F);
         this.box(kx % 2 == 0 ? trim : "f4f1e6", -31.0F, 5.5F, zc + kx * 11 + 0.5F, 0.05F, 2.4F, 0.9F);
      }
   }

   private void ballAt(double t) {
      this.ball[0] = (float)(13.0 * Math.sin(t * 0.23 + 2.0) + 5.0 * Math.sin(t * 0.61));
      this.ball[1] = (float)(24.0 * Math.sin(t * 0.19) + 7.0 * Math.sin(t * 0.47 + 1.0));
   }

   private void playerAt(int side, int n, double t) {
      this.ballAt(t);
      float bx = this.ball[0];
      float bz = this.ball[1];
      float fx = FORMATION[n][0] * 22.0F * 0.9F;
      float fz = FORMATION[n][1] * 34.0F * side;
      if (n == 0) {
         fx = MathUtils.clamp(bx * 0.25F, -3.0F, 3.0F);
      } else {
         fx += bx * 0.3F + (float)Math.sin(t * 0.7 + n * 2.1 + side) * 1.2F;
         fz += bz * 0.38F + (float)Math.cos(t * 0.5 + n * 1.3 + side) * 1.5F;
         float d = (float)Math.hypot(bx - fx, bz - fz);
         float w = MathUtils.clamp(1.0F - d / 15.0F, 0.0F, 1.0F);
         w *= w * 0.9F;
         fx += (bx + side * 0.7F - fx) * w;
         fz += (bz + side * 0.6F - fz) * w;
      }

      this.spot[0] = MathUtils.clamp(fx, -21.5F, 21.5F);
      this.spot[1] = MathUtils.clamp(fz, -33.5F, 33.5F);
   }

   private void player(float x, float z, float heading, float speed, String shirt, String shorts, String skin, double phase) {
      this.humanX = x;
      this.humanZ = z;
      this.humanBase = 0.12F;
      this.humanScale = 1.0F;
      this.aim(heading);
      float swing = (float)Math.sin(phase) * 0.42F * Math.min(1.0F, speed / 3.5F);
      this.humanLimb(skin, -0.1F, 0.86F, 0.0F, -0.1F, 0.1F, swing * 0.8F, 0.13F);
      this.humanLimb(skin, 0.1F, 0.86F, 0.0F, 0.1F, 0.1F, -swing * 0.8F, 0.13F);
      this.humanPart("box", shorts, 0.0F, 0.9F, 0.0F, 0.36F, 0.26F, 0.24F);
      this.humanPart("box", shirt, 0.0F, 1.27F, 0.0F, 0.42F, 0.52F, 0.25F);
      this.humanLimb(shirt, -0.26F, 1.46F, 0.0F, -0.3F, 1.0F, -swing * 0.5F, 0.1F);
      this.humanLimb(shirt, 0.26F, 1.46F, 0.0F, 0.3F, 1.0F, swing * 0.5F, 0.1F);
      this.humanPart("sphere", skin, 0.0F, 1.68F, 0.0F, 0.24F, 0.26F, 0.24F);
   }

   private void stadiumLife(float night) {
      this.visiblePlayers = 0;
      if (this.expressway) {
         double time = this.simulation.time();

         for (JourneySimulation.Chunk c : this.simulation.chunksNear(220.0, 340.0)) {
            if (this.stadium(c)) {
               float zc = (float)(c.start - this.origin) + this.stadiumZ(c);
               this.cullCenter.set(-68.0F, 2.0F, zc);
               if (this.seen(this.cullCenter, 48.0F) && !(this.camera.position.dst(this.cullCenter) > 340.0F)) {
                  if (c.id == this.goalChunk && this.goalTime() >= 0.0) {
                     this.goalScene((float)this.goalTime(), zc, night);
                  } else {
                     if (night > 0.15F) {
                        for (int a = -1; a <= 1; a++) {
                           for (int b = -1; b <= 1; b += 2) {
                              this.overlays.pool(-68.0F + a * 15, 0.2F, zc + b * 18, 44.0F, 0.86F, 1.0F, 0.82F, 0.2F * night);
                           }
                        }
                     }

                     this.ballAt(time);
                     float bx = this.ball[0];
                     float bz = this.ball[1];
                     this.put(
                        this.moving,
                        true,
                        "sphere",
                        "f6f6f2",
                        -68.0F + bx,
                        0.3F + Math.abs((float)Math.sin(time * 2.3)) * 0.35F,
                        zc + bz,
                        0.34F,
                        0.34F,
                        0.34F,
                        0.0F,
                        0.0F,
                        false
                     );

                     for (int side = -1; side <= 1; side += 2) {
                        for (int n = 0; n < FORMATION.length; n++) {
                           this.playerAt(side, n, time - 0.25);
                           float ox = this.spot[0];
                           float oz = this.spot[1];
                           this.playerAt(side, n, time);
                           float speed = (float)Math.hypot(this.spot[0] - ox, this.spot[1] - oz) * 4.0F;
                           float heading = speed > 0.3F
                              ? (float)Math.toDegrees(Math.atan2(this.spot[0] - ox, this.spot[1] - oz))
                              : (float)Math.toDegrees(Math.atan2(bx - this.spot[0], bz - this.spot[1]));
                           String shirt = n == 0 ? (side > 0 ? "3aa05a" : "e07a2e") : (side > 0 ? "d6302c" : "2c5cbe");
                           String shorts = n == 0 ? "26221f" : (side > 0 ? "f4f1e6" : "f0c83c");
                           this.player(
                              -68.0F + this.spot[0],
                              zc + this.spot[1],
                              heading,
                              speed,
                              shirt,
                              shorts,
                              SKINS[Math.floorMod(n * 3 + side + (this.avenue ? n : 2), SKINS.length)],
                              time * 9.0 + n * 1.7 + side
                           );
                           this.visiblePlayers++;
                        }
                     }

                     this.ballAt(time - 1.45);
                     float rx0 = this.ball[0];
                     float rz0 = this.ball[1];
                     this.ballAt(time - 1.2);
                     this.player(
                        -68.0F + MathUtils.clamp(this.ball[0] - 3.0F, -22.0F, 22.0F),
                        zc + MathUtils.clamp(this.ball[1] - 3.5F, -34.0F, 34.0F),
                        (float)Math.toDegrees(Math.atan2(this.ball[0] - rx0, this.ball[1] - rz0)),
                        (float)Math.hypot(this.ball[0] - rx0, this.ball[1] - rz0) * 4.0F,
                        "1b1d20",
                        "1b1d20",
                        SKINS[2],
                        time * 9.0
                     );
                     this.visiblePlayers++;
                     double beat = time / 7.0;
                     int turn = (int)Math.floor(beat);
                     if (JourneySimulation.noise(turn * 31L + c.id) < 0.6) {
                        this.overlays
                           .say(
                              this.camera,
                              "match",
                              turn,
                              -101.0F,
                              9.5F,
                              zc + (float)(JourneySimulation.noise(turn * 17L + 3L) - 0.5) * 50.0F,
                              (float)((beat - turn) * 7.0),
                              3.2F
                           );
                     }
                  }
               }
            }
         }
      }
   }

   private void venueBuilding(float z, long seed, int kind) {
      boolean mall = kind == 1;
      String city = this.avenue ? "nyc" : "lagos";
      String sign = (mall ? "mall_" : "hotel_") + city;
      String stone = this.avenue ? "b9ae9a" : "e6dcc4";
      String trim = mall ? (this.avenue ? "1c2c5c" : "96222a") : (this.avenue ? "3a2e2a" : "18484e");
      String metal = "8a9096";
      float face = z - 11.5F;
      this.surfaceBox("paving", "cfc8b4", 30.5F, 0.2F, z - 0.25F, 15.0F, 0.06F, 22.5F);
      this.box("a9a595", mall ? 38.0F : 34.0F, 0.12F, face - (mall ? 17.75F : 16.25F), mall ? 40.6F : 32.6F, 0.3F, mall ? 36.1F : 33.1F);
      MeshBuilder g = this.lm(18.0F, 0.0F);
      if (mall) {
         float cx = 38.0F;
         float cz = -17.75F;
         float w = 40.0F;
         float d = 35.5F;
         float top = 9.6F;
         this.lmBlock(g, "shopfront", cx, cz, w, d, 0.0F, 4.4F, 4.44F, 4.4F, 9);
         this.lmBlock(g, "cladding", cx, cz, w, d, 0.0F, 4.4F, 5.0F, 4.4F, 6);
         this.lmBlock(g, "stone", cx, cz, w, d, 4.4F, top, 5.0F, 5.2F, 15);
         this.lmFlat(g, "roof_white", cx, cz, w, d, top, 8, 7);

         for (int e = -1; e <= 1; e += 2) {
            this.lmBox(g, "stone", cx, top + 0.3F, cz + e * (d * 0.5F - 0.2F), w, 0.6F, 0.4F);
            this.lmBox(g, "stone", cx + e * (w * 0.5F - 0.2F), top + 0.3F, cz, 0.4F, 0.6F, d);
         }

         this.lmBlock(g, "doors", 30.0F, 1.25F, 9.0F, 2.5F, 0.0F, 4.4F, 4.5F, 4.4F, 1);
         this.lmBlock(g, "shopfront", 30.0F, 1.25F, 9.0F, 2.5F, 0.0F, 4.4F, 2.5F, 4.4F, 12);
         this.lmBlock(g, "glass_blue", 30.0F, 1.25F, 9.0F, 2.5F, 4.4F, 12.6F, 3.0F, 2.73F, 13);
         this.lmBlock(g, "glass_blue", 30.0F, 1.25F, 9.0F, 2.5F, top, 12.6F, 3.0F, 3.0F, 2);
         this.lmFlat(g, "cladding", 30.0F, 1.25F, 9.4F, 2.9F, 12.6F, 1, 1);
         this.lmSlope(g, "glass_blue", 27.0F, top, -31.0F, 0.0F, 0.0F, 29.0F, 3.0F, 2.4F, 0.0F, 9, 1);
         this.lmSlope(g, "glass_blue", 33.0F, top, -2.0F, 0.0F, 0.0F, -29.0F, -3.0F, 2.4F, 0.0F, 9, 1);
         this.lmBox(g, "cladding", 30.0F, top + 2.4F, -16.5F, 0.3F, 0.3F, 29.2F);
         this.lmQuad(g, sign, 37.0F, 4.75F, 0.07F, 1.0F, 0.0F, 9.0F, 4.5F);
         this.lmQuad(g, sign, 17.93F, 4.75F, -14.0F, 0.0F, 1.0F, 9.0F, 4.5F);
         this.lmQuad(g, sign, 28.5F, 4.75F, -35.57F, -1.0F, 0.0F, 9.0F, 4.5F);

         for (int k = 0; k < 6; k++) {
            this.lmBox(g, "cladding", k % 2 == 0 ? 22.5F : 44 + k * 2, top + 0.95F, -6.0F - k * 4.8F, 3.0F, 1.9F, 2.2F);
         }

         this.lmBox(g, "cladding", 50.0F, top + 1.6F, -8.0F, 6.0F, 3.2F, 5.0F);
      } else {
         String rooms = this.avenue ? "rooms_brick" : "rooms_stone";
         float cx = 34.0F;
         float cz = -16.25F;
         float w = 32.0F;
         float d = 32.5F;
         float deck = 8.4F;
         float top = deck + 25.6F;
         this.lmBlock(g, "shopfront", cx, cz, w, d, 0.0F, 4.2F, 4.0F, 4.2F, 9);
         this.lmBlock(g, "stone", cx, cz, w, d, 0.0F, 4.2F, 5.0F, 4.2F, 6);
         this.lmBlock(g, "stone", cx, cz, w, d, 4.2F, deck, 5.0F, 4.2F, 15);
         this.lmFlat(g, "terrazzo", cx, cz, w, d, deck, 6, 6);

         for (int e = -1; e <= 1; e += 2) {
            this.lmBox(g, "stone", cx, deck + 0.5F, cz + e * (d * 0.5F - 0.15F), w, 1.0F, 0.3F);
            this.lmBox(g, "stone", cx + e * (w * 0.5F - 0.15F), deck + 0.5F, cz, 0.3F, 1.0F, d);
         }

         this.lmBlock(g, rooms, 43.0F, -20.5F, 14.0F, 24.0F, deck, top, 4.7F, 6.4F, 15);
         this.lmBlock(g, "stone", 43.0F, -20.5F, 14.7F, 24.7F, top, top + 1.8F, 7.0F, 1.8F, 15);
         this.lmFlat(g, "cladding", 43.0F, -20.5F, 14.7F, 24.7F, top + 1.8F, 2, 3);

         for (int f = 1; f < 4; f++) {
            this.lmBox(g, "stone", 43.0F, deck + f * 6.4F, -20.5F, 14.3F, 0.22F, 24.3F);
         }

         this.lmBox(g, "cladding", 43.0F, top + 2.8F, -24.0F, 5.0F, 2.0F, 6.0F);
         this.lmBox(g, "cladding", 40.0F, top + 2.3F, -14.0F, 2.4F, 1.0F, 2.4F);
         this.lmQuad(g, sign, 38.0F, top + 1.8F, -8.6F, 1.0F, 0.0F, 10.0F, 5.0F);
         this.lmQuad(g, sign, 48.0F, top + 1.8F, -32.4F, -1.0F, 0.0F, 10.0F, 5.0F);
         this.lmQuad(g, sign, 36.1F, top + 1.8F, -25.5F, 0.0F, 1.0F, 10.0F, 5.0F);
         this.lmBox(g, "cladding", 43.0F, top + 4.3F, -8.9F, 10.4F, 5.4F, 0.3F);
         this.lmBox(g, "cladding", 43.0F, top + 4.3F, -32.1F, 10.4F, 5.4F, 0.3F);
         this.lmBox(g, "cladding", 36.4F, top + 4.3F, -20.5F, 0.3F, 5.4F, 10.4F);
         this.lmQuad(g, sign, 37.0F, 4.6F, 0.07F, 1.0F, 0.0F, 7.0F, 3.5F);
         this.lmQuad(g, sign, 17.93F, 4.6F, -12.0F, 0.0F, 1.0F, 7.0F, 3.5F);
      }

      this.lmQuad(g, "sign_taxi", 17.95F, 2.2F, 6.2F, 1.0F, 0.0F, 0.9F, 0.9F);
      this.lmQuad(g, "sign_taxi", 18.85F, 2.2F, 6.18F, -1.0F, 0.0F, 0.9F, 0.9F);
      this.lmQuad(g, "sign_ev", 17.6F, 3.3F, 15.98F, 1.0F, 0.0F, 0.8F, 0.8F);
      this.lmQuad(g, "sign_p", 23.2F, 2.5F, 22.56F, 1.0F, 0.0F, 0.9F, 0.9F);
      this.lmQuad(g, sign, 8.84F, 3.4F, -3.9F, 0.0F, 1.0F, 2.8F, 1.4F);
      this.lmQuad(g, sign, 9.36F, 3.4F, -1.1F, 0.0F, -1.0F, 2.8F, 1.4F);
      this.lmEnd(g, 18.0F, face);
      this.box(trim, 9.1F, 2.6F, z - 14.0F, 0.5F, 5.2F, 3.0F);
      this.box("eef0ee", 9.1F, 5.3F, z - 14.0F, 0.6F, 0.2F, 3.2F);
      this.box(metal, 18.4F, 1.1F, z - 5.3F, 0.08F, 2.2F, 0.08F);
      this.box(metal, 23.65F, 1.25F, z + 11.1F, 0.08F, 2.5F, 0.08F);
      float deep = mall ? 4.2F : 6.6F;
      float cz0 = face + (mall ? 2.5F : 0.0F);
      float ch = mall ? 4.9F : 5.3F;
      this.box("eef0ee", 30.0F, ch + 0.25F, cz0 + deep * 0.5F, 10.0F, 0.5F, deep);
      this.box(trim, 30.0F, ch + 0.25F, cz0 + deep * 0.5F, 10.1F, 0.28F, deep + 0.1F);

      for (int sx = -1; sx <= 1; sx += 2) {
         this.box(stone, 30.0F + sx * 4.5F, ch * 0.5F, cz0 + deep - 0.5F, 0.5F, ch, 0.5F);
         if (!mall) {
            this.box(stone, 30.0F + sx * 4.5F, ch * 0.5F, cz0 + 0.6F, 0.5F, ch, 0.5F);
         }
      }

      for (int a = -1; a <= 1; a++) {
         for (int b = 0; b < 2; b++) {
            this.put(this.world, false, "glass", "fff2c8", 30 + a * 3, ch - 0.04F, cz0 + deep * (0.3F + b * 0.42F), 1.3F, 0.06F, 1.0F, 0.0F, 0.0F, false);
         }
      }

      this.box("7a2f2a", 30.0F, 0.235F, cz0 + deep * 0.5F, 3.2F, 0.02F, deep);

      for (float bz = z - 9.5F; bz < z + 10.0F; bz += 2.3F) {
         this.put(this.world, false, "cylinder", "5d6264", 23.6F, 0.62F, bz, 0.22F, 0.8F, 0.22F, 0.0F, 0.0F, false);
      }

      for (int k = 0; k < 3; k++) {
         float px = 37.0F;
         float pz = z - 7.5F + k * 7.6F;
         this.box("a59f8c", px, 0.5F, pz, 2.2F, 0.6F, 2.2F);
         this.box("3d6b3a", px, 0.84F, pz, 1.9F, 0.12F, 1.9F);
         if (this.avenue) {
            this.tree(px, pz, 0.7F, false, seed + k * 7);
         } else {
            this.palm(px, pz, seed + k * 7);
         }
      }

      for (int kx = 0; kx < 3; kx++) {
         float px = 24.6F;
         float pz = z + 6.2F + kx * 1.9F;
         this.box(metal, px, 3.4F, pz, 0.09F, 6.6F, 0.09F);
         this.box(kx == 1 ? "f4f1e6" : trim, px + 0.5F, 5.2F, pz, 0.9F, 2.4F, 0.05F);
      }

      if (mall) {
         this.box(metal, 26.5F, 1.2F, z + 9.6F, 0.06F, 0.06F, 3.2F);

         for (int e = -1; e <= 1; e += 2) {
            this.box(metal, 26.5F, 0.7F, z + 9.6F + e * 1.6F, 0.06F, 1.0F, 0.06F);
         }

         for (int kx = 0; kx < 4; kx++) {
            this.box("c9ccc6", 26.5F, 0.62F, z + 8.4F + kx * 0.7F, 0.8F, 0.7F, 0.5F);
         }

         for (int kx = 0; kx < 4; kx++) {
            this.box("a59f8c", 19.6F + kx * 1.3F, 0.5F, face + 0.9F, 1.0F, 0.6F, 0.8F);
            this.shrub(19.6F + kx * 1.3F, face + 0.9F, 0.45F, seed + kx * 5);
         }
      } else {
         float fx = 31.0F;
         float fz = z + 4.4F;
         this.put(this.world, false, "cylinder", "c9c2ae", fx, 0.42F, fz, 5.2F, 0.5F, 5.2F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "58b6d0", fx, 0.5F, fz, 4.6F, 0.38F, 4.6F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "c9c2ae", fx, 0.8F, fz, 1.2F, 0.9F, 1.2F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "dff2f8", fx, 1.9F, fz, 0.16F, 1.6F, 0.16F, 0.0F, 0.0F, false);
         this.put(this.world, false, "sphere", "dff2f8", fx, 2.7F, fz, 0.6F, 0.4F, 0.6F, 0.0F, 0.0F, false);

         for (int kx = 0; kx < 6; kx++) {
            this.put(
               this.world,
               false,
               "cylinder",
               "dff2f8",
               fx + MathUtils.cosDeg(kx * 60) * 1.5F,
               0.95F,
               fz + MathUtils.sinDeg(kx * 60) * 1.5F,
               0.08F,
               0.7F,
               0.08F,
               0.0F,
               0.0F,
               false
            );
         }

         float py = 8.4F;
         float pz = face - 12.0F;
         this.surfaceBox("water", "3fb0cc", 25.0F, py + 0.06F, pz, 9.0F, 0.1F, 14.0F);
         this.box("eef0ee", 25.0F, py + 0.03F, pz, 10.0F, 0.1F, 15.0F);

         for (int kx = 0; kx < 5; kx++) {
            this.box("f4f1e6", 31.6F, py + 0.3F, pz - 5.6F + kx * 2.8F, 1.9F, 0.16F, 0.7F);
            this.box("f4f1e6", 32.4F, py + 0.5F, pz - 5.6F + kx * 2.8F, 0.5F, 0.4F, 0.7F);
         }

         for (int kx = 0; kx < 3; kx++) {
            this.box(metal, 33.6F, py + 1.1F, pz - 4.2F + kx * 4.2F, 0.07F, 2.2F, 0.07F);
            this.put(this.world, false, "cylinder", kx == 1 ? "f4f1e6" : trim, 33.6F, py + 2.2F, pz - 4.2F + kx * 4.2F, 2.4F, 0.14F, 2.4F, 0.0F, 0.0F, false);
         }

         this.box("5a4630", 26.6F, 0.75F, face + 5.2F, 0.7F, 1.1F, 0.5F);
         this.box("c9a45a", 26.6F, 1.32F, face + 5.2F, 0.8F, 0.06F, 0.6F);
      }

      for (int kx = 0; kx <= 4; kx++) {
         this.box("dedcc4", 23.45F + kx * 3.1F, 0.228F, z + 15.6F, 0.1F, 0.02F, 5.2F);
      }

      for (float lz : new float[]{z - 2.0F, z + 11.6F}) {
         this.box(metal, 37.2F, 3.3F, lz, 0.14F, 6.2F, 0.14F);
         this.put(this.world, false, "sphere", "f1d49b", 37.2F, 6.45F, lz, 0.7F, 0.24F, 0.7F, 0.0F, 0.0F, true);
      }
   }

   private void traderPitch(float x, float z, long seed) {
      String[] canopy = new String[]{"c8392e", "e3b53c", "2f6fae", "3d8a55", "ece6d2", "d2762c"};
      this.box("5d5f5c", x, 1.2F, z, 0.07F, 2.4F, 0.07F);
      this.put(this.world, false, "glass", "f6d38a", x + 0.12F, 1.9F, z, 0.16F, 0.2F, 0.16F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cone", canopy[(int)(JourneySimulation.noise(seed) * canopy.length)], x, 2.45F, z, 2.5F, 0.55F, 2.5F, 0.0F, 0.0F, false);
      this.box("8b6b45", x + 0.2F, 0.72F, z + 0.55F, 1.3F, 0.08F, 0.8F);
      this.box("6d5335", x + 0.2F, 0.36F, z + 0.55F, 1.1F, 0.7F, 0.6F);
      String[] goods = new String[]{"d94a36", "e9c23f", "4c8c3f", "e98b2d"};

      for (int k = 0; k < 3; k++) {
         this.box(goods[(int)(JourneySimulation.noise(seed + k * 5 + 9L) * goods.length)], x - 0.2F + k * 0.4F, 0.86F, z + 0.55F, 0.3F, 0.2F, 0.45F);
      }
   }

   private boolean cityFrontage(JourneySimulation.Chunk c, int side, float z, double urban, long seed) {
      if (this.kit != null && !(urban < 0.42)) {
         if (this.avenue) {
            return this.avenueFrontage(c, side, z, seed);
         } else {
            boolean near = side > 0;
            int district = this.district(c);
            if (district == 2) {
               float yawI = side > 0 ? 90.0F : -90.0F;
               this.surfaceBox("grass", "5d8c4b", side * 33, -0.01F, z, 44.0F, 0.1F, 18.0F);
               this.surfaceBox("paving", "b9b6a6", side * 9.75F, 0.1F, z, 2.1F, 0.24F, 18.0F);
               this.box("ece7da", side * 10.9F, 1.42F, z, 0.35F, 2.6F, 18.0F);
               this.box("b8b09c", side * 10.9F, 2.78F, z, 0.5F, 0.12F, 18.0F);
               if (JourneySimulation.noise(seed + 41L) < 0.5) {
                  this.box("3d4245", side * 10.7F, 1.3F, z + 4.0F, 0.12F, 2.3F, 4.2F);
                  this.box("dcd6c8", side * 10.9F, 2.98F, z + 4.0F, 0.7F, 0.5F, 5.0F);
               }

               this.box("4c7a3c", side * 12.1F, 0.75F, z, 0.9F, 1.3F, 17.0F);
               if (near) {
                  if (JourneySimulation.noise(seed + 57L) < 0.78) {
                     this.cityBlock(side * 21.5F, z, 11.5F, 9.0F, 1 + (int)(JourneySimulation.noise(seed + 58L) * 2.0), seed, yawI, false);
                  }

                  this.tree(side * 14.2F, z - 6.0F, 0.6F + (float)JourneySimulation.noise(seed + 5L) * 0.12F, false, seed + 5L);
               } else {
                  if (JourneySimulation.noise(seed + 57L) < 0.74) {
                     this.cityBlock(
                        side * 26,
                        z,
                        13.5F + (float)JourneySimulation.noise(seed + 59L) * 3.0F,
                        12.0F,
                        5 + (int)(JourneySimulation.noise(seed + 58L) * 7.0),
                        seed,
                        yawI,
                        false
                     );
                  }

                  this.tree(side * 9.4F, z + 1.0F, 1.1F + (float)JourneySimulation.noise(seed + 8L) * 0.25F, false, seed + 8L);
                  this.tree(side * 14.5F, z - 5.0F, 1.0F + (float)JourneySimulation.noise(seed + 5L) * 0.3F, false, seed + 5L);
                  this.tree(side * 15.5F, z + 6.0F, 0.9F + (float)JourneySimulation.noise(seed + 6L) * 0.3F, false, seed + 6L);
                  if (JourneySimulation.noise(seed + 61L) < 0.6) {
                     this.cityBlock(side * 48, z, 13.0F, 12.0F, 4 + (int)(JourneySimulation.noise(seed + 62L) * 6.0), seed + 3L, yawI + 180.0F, false);
                  }
               }

               return true;
            } else if (district == 4 && !near && JourneySimulation.noise(seed + 61L) < 0.5) {
               float tw = 13.0F + (float)JourneySimulation.noise(seed + 63L) * 3.5F;
               float td = 11.0F + (float)JourneySimulation.noise(seed + 64L) * 4.0F;
               this.surfaceBox("paving", "c4c3b8", side * 14.5F, 0.1F, z, 12.0F, 0.24F, 18.0F);
               this.tower(side * (12.6F + td * 0.5F), z, td, tw, 7 + (int)(JourneySimulation.noise(seed + 65L) * 12.0), seed);
               if (JourneySimulation.noise(seed + 66L) < 0.7) {
                  this.cityBlock(side * 39, z, 13.0F, 10.0F, 3 + (int)(JourneySimulation.noise(seed + 67L) * 4.0), seed + 7L, side > 0 ? 90.0F : -90.0F, false);
               }

               return true;
            } else {
               float w = 15.2F + (float)JourneySimulation.noise(seed + 21L) * 2.2F;
               float d = 8.5F + (float)JourneySimulation.noise(seed + 34L) * 4.0F;
               int floors = near ? (JourneySimulation.noise(seed + 57L) < 0.7 ? 1 : 2) : 2 + (int)(JourneySimulation.noise(seed + 57L) * urban * 4.2);
               if (district == 4 && !near) {
                  floors = 3 + (int)(JourneySimulation.noise(seed + 57L) * 4.0);
               }

               float front = this.expressway && near ? (district == 4 ? 12.6F : 15.3F) : 10.3F;
               float yaw = side > 0 ? 90.0F : -90.0F;
               this.cityBlock(side * (front + d * 0.5F), z, w, d, floors, seed, yaw, true);
               this.surfaceBox("paving", "b9b6a6", side * (8.95F + front) * 0.5F, 0.1F, z, front - 8.95F + 0.5F, 0.24F, 18.0F);
               boolean byBay = side > 0 && this.nearFareBay(c, z, 17.0F);
               if (!byBay && district != 4 && JourneySimulation.noise(seed + 77L) < 0.62) {
                  this.traderPitch(side * 9.45F, z + (float)(JourneySimulation.noise(seed + 79L) - 0.5) * 9.0F, seed + 83L);
               }

               if (this.expressway && near && district != 4) {
                  for (int k = 0; k < 3; k++) {
                     if (JourneySimulation.noise(seed + k * 13L + 101L) < 0.7) {
                        this.traderPitch(
                           side * (11.4F + k % 2 * 2.2F),
                           z - 6.0F + k * 6 + (float)(JourneySimulation.noise(seed + k * 7L + 103L) - 0.5) * 3.0F,
                           seed + k * 29L + 107L
                        );
                     }
                  }
               }

               if (c.terrain == JourneySimulation.Terrain.TOWN && Math.abs(c.start + z - (c.stopLine() + 10.0)) < 38.0) {
                  return true;
               } else {
                  float depth = front + d + 4.5F;

                  for (int row = 1; row <= 3; row++) {
                     long s = seed + row * 1009L;
                     float rw = 10.0F + (float)JourneySimulation.noise(s + 1L) * 6.5F;
                     float rd = 8.0F + (float)JourneySimulation.noise(s + 2L) * 5.0F;
                     if (JourneySimulation.noise(s + 3L) < 0.86) {
                        this.cityBlock(
                           side * (depth + rd * 0.5F),
                           z + (float)(JourneySimulation.noise(s + 4L) - 0.5) * (17.0F - rw),
                           rw,
                           rd,
                           near ? 1 + (int)(JourneySimulation.noise(s + 5L) * 2.0) : 1 + (int)(JourneySimulation.noise(s + 5L) * urban * 4.4),
                           s,
                           JourneySimulation.noise(s + 6L) < 0.5 ? yaw : yaw + 180.0F,
                           false
                        );
                     }

                     depth += rd + 3.0F + (float)JourneySimulation.noise(s + 7L) * 3.0F;
                  }

                  return true;
               }
            }
         }
      } else {
         return false;
      }
   }

   private float rx(double x) {
      return this.expressway ? (float)TrafficSimulation.expresswayX(x) : (float)x;
   }

   private double urbanAt(double worldZ) {
      double value = this.simulation.settlementAt(worldZ);
      return this.expressway ? Math.max(0.5, value) : value;
   }

   private void shiftRoadside() {
      ArrayIterator i = this.world.iterator();

      while (i.hasNext()) {
         ModelInstance item = (ModelInstance)i.next();
         float x = item.transform.val[12];
         if (Math.abs(x) >= 5.5F) {
            item.transform.val[12] = x + Math.signum(x) * 5.3F;
         }
      }

      for (int ix = 0; ix < this.buildingTrees.size(); ix++) {
         JourneyApplication.TreeVisual t = this.buildingTrees.get(ix);
         if (Math.abs(t.x) >= 5.5F) {
            this.buildingTrees.set(ix, new JourneyApplication.TreeVisual(t.x + Math.signum(t.x) * 5.3F, t.z, t.scale, t.pine, t.seed, t.color));
         }
      }

      for (int ix = 0; ix < this.buildingMediaBoards.size(); ix++) {
         JourneyApplication.MediaBoard b = this.buildingMediaBoards.get(ix);
         if (Math.abs(b.x) >= 5.5F) {
            this.buildingMediaBoards.set(ix, new JourneyApplication.MediaBoard(b.x + Math.signum(b.x) * 5.3F, b.y, b.z, b.w, b.h, b.facing));
         }
      }
   }

   private void slab(String color, float x, float y, float z, float w, float h, float d, float pitch) {
      ModelInstance i = this.instance("box", color, false, false);
      i.transform.setToTranslation(x, y, z).rotate(Vector3.X, pitch).scale(w, h, d);
      this.world.add(i);
   }

   private void bandedBarrier(float x, float from, float to, float width, float height, float y) {
      int first = (int)Math.floor(from / 2.0F);

      for (int k = first; k * 2 < to; k++) {
         float a = Math.max(from, (float)(k * 2));
         float b = Math.min(to, (float)(k * 2 + 2));
         if (!(b - a < 0.05F)) {
            this.box(Math.floorMod(k, 2) == 0 ? "1f2123" : "e4e2d8", x, y + height * 0.5F, (a + b) * 0.5F, width, height, b - a);
         }
      }
   }

   private void medianLamp(float z, long seed) {
      this.box("6d7375", 0.0F, 5.2F, z, 0.2F, 9.6F, 0.2F);
      this.box("6d7375", 0.0F, 9.9F, z, 3.9F, 0.12F, 0.14F);

      for (int side : new int[]{-1, 1}) {
         this.box("5d6264", side * 1.75F, 9.82F, z, 0.9F, 0.1F, 0.34F);
         this.put(this.world, false, "sphere", "f1d49b", side * 1.75F, 9.72F, z, 0.8F, 0.16F, 0.3F, 0.0F, 0.0F, true);
         this.recordLampPool(side * 3.2F, 0.215F, z, 11.5F, false);
      }

      String[] cloth = new String[]{"c8392e", "e3b53c", "2f6fae", "3d8a55", "ece6d2", "7a3f96"};
      if (!this.avenue && JourneySimulation.noise(seed + 3L) < 0.7) {
         String c = cloth[(int)(JourneySimulation.noise(seed + 5L) * cloth.length)];

         for (int side : new int[]{-1, 1}) {
            this.box(c, side * 0.62F, 6.3F, z, 0.9F, 2.0F, 0.05F);
            if (this.kit != null) {
               int col = Math.floorMod((int)seed + (side > 0 ? 1 : 0), this.kit.shops);
               this.kitQuad(
                  "lagos:banner:" + Math.floorMod(seed, 16), CityKit.SlotKind.POLE_BANNER, col, this.kit.shopRow, side * 0.62F, 6.3F, z - 0.035F, 0.86F, 1.86F, -1.0F
               );
            } else {
               this.box("f3efe2", side * 0.62F, 5.75F, z - 0.03F, 0.7F, 0.5F, 0.03F);
            }
         }
      }
   }

   private void palm(float x, float z, long seed) {
      float h = 6.5F + (float)JourneySimulation.noise(seed + 1L) * 3.0F;
      float lean = (float)(JourneySimulation.noise(seed + 2L) - 0.5) * 1.2F;
      this.segment(this.world, false, "bark", "8a7a5e", x, 0.0F, z, x + lean, h, z + lean * 0.5F, 0.28F);
      String[] green = new String[]{"3f7a3a", "4c8a3f", "356b35"};
      String leaf = green[(int)(JourneySimulation.noise(seed + 3L) * green.length)];

      for (int k = 0; k < 7; k++) {
         float yaw = k * 51.4F + (float)JourneySimulation.noise(seed + k) * 20.0F;
         double a = Math.toRadians(yaw);
         this.put(
            this.world,
            false,
            "sphere",
            leaf,
            x + lean + (float)Math.cos(a) * 1.25F,
            h - 0.25F,
            z + lean * 0.5F - (float)Math.sin(a) * 1.25F,
            3.0F,
            0.22F,
            0.85F,
            yaw,
            -22.0F,
            false
         );
      }

      this.put(this.world, false, "sphere", "5b4a2e", x + lean, h - 0.2F, z + lean * 0.5F, 0.7F, 0.6F, 0.7F, 0.0F, 0.0F, false);
   }

   private void thirdMainlandLamp(float z) {
      this.box("7d8487", 0.0F, 5.4F, z, 0.22F, 10.2F, 0.22F);

      for (int side : new int[]{-1, 1}) {
         this.segment(this.world, false, "cylinder", "7d8487", 0.0F, 8.9F, z, side * 1.15F, 10.15F, z, 0.14F);
         this.segment(this.world, false, "cylinder", "7d8487", side * 1.15F, 10.15F, z, side * 2.35F, 10.6F, z, 0.1F);
         this.box("5d6264", side * 2.35F, 10.68F, z, 0.92F, 0.12F, 0.36F);
         this.put(this.world, false, "sphere", "ffcf78", side * 2.35F, 10.56F, z, 0.82F, 0.18F, 0.32F, 0.0F, 0.0F, true);
         this.recordLampPool(side * 3.6F, 0.215F, z, 12.5F, false);
      }
   }

   private void lagosBridgeGantry(float gz) {
      this.box("8a9096", 12.4F, 4.2F, gz, 0.35F, 8.4F, 0.35F);
      this.box("8a9096", 0.0F, 4.2F, gz, 0.35F, 8.4F, 0.35F);
      this.box("8a9096", 6.2F, 7.7F, gz, 12.6F, 0.36F, 0.36F);
      this.box("8a9096", 6.2F, 9.0F, gz, 12.6F, 0.24F, 0.24F);
      this.box("6d7375", 6.2F, 8.35F, gz, 0.16F, 1.3F, 0.16F);
      MeshBuilder g = this.lm(6.3F, gz);
      this.lmBox(g, "cladding", 6.3F, 7.6F, gz, 8.0F, 3.0F, 0.24F);
      this.lmQuad(g, "fork_lagos", 10.1F, 6.3F, gz - 0.14F, -1.0F, 0.0F, 7.6F, 2.6F);
      this.lmEnd(g, 6.3F, gz);

      for (int k = -1; k <= 1; k++) {
         this.put(this.world, false, "sphere", "f6e7b0", 6.3F + k * 2.4F, 9.15F, gz - 0.5F, 0.32F, 0.14F, 0.28F, 0.0F, 0.0F, true);
      }
   }

   private void distantSkyline(JourneySimulation.Chunk c, float start, float end) {
      if (this.avenue) {
         this.box("8d8e86", -205.0F, -8.0F, (start + end) * 0.5F, 150.0F, 16.0F, end - start);
      } else {
         this.box("9a9478", -205.0F, -1.6F, (start + end) * 0.5F, 150.0F, 3.0F, end - start);
      }

      for (int k = 0; k < (end - start) / 21.0F; k++) {
         long seed = c.seed + k * 211L;
         float z = start + 10.0F + k * 21 + (float)JourneySimulation.noise(seed + 1L) * 8.0F;
         float x = -150.0F - (float)JourneySimulation.noise(seed + 2L) * 70.0F;
         float h = (this.avenue ? 34 : 22) + (float)Math.pow(JourneySimulation.noise(seed + 3L), 2.1) * (this.avenue ? 125 : 82);
         float w = 11.0F + (float)JourneySimulation.noise(seed + 4L) * 10.0F;
         float d = w * 0.8F;
         String[] tone = new String[]{"6f7f8c", "7d8790", "5f6f7f", "8a8f93", "66788a"};
         String[] viTone = new String[]{"5b7486", "6f8494", "c8ccc8", "3e5b70", "85939b"};
         String col = (this.avenue ? tone : viTone)[(int)(JourneySimulation.noise(seed + 5L) * 5.0)];
         this.box(col, x, h * 0.5F, z, w, h, d);
         if (!this.avenue) {
            float face = x + w * 0.5F + 0.08F;

            for (float y = 8.0F; y < h - 4.0F; y += 8.0F) {
               boolean lit = JourneySimulation.noise(seed + (long)y * 5L + 11L) < 0.42;
               this.put(this.world, false, lit ? "glass" : "pane", "36586e", face, y, z, 0.14F, 3.6F, d * 0.78F, 0.0F, 0.0F, false);
            }
         }

         if (h > (this.avenue ? 60.0F : 52.0F)) {
            this.box("59646e", x, h + 1.2F, z, w * 0.5F, 2.4F, d * 0.5F);
            this.box("4d555c", x, h + 7.0F, z, 0.5F, 10.0F, 0.5F);
            if (!this.avenue) {
               this.put(this.world, false, "sphere", "ff4238", x, h + 12.2F, z, 0.75F, 0.75F, 0.75F, 0.0F, 0.0F, true);
            }
         }
      }
   }

   private int district(JourneySimulation.Chunk c) {
      if (!this.expressway) {
         return 0;
      } else {
         int i = Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP);
         return i < 6 ? 0 : (i < 9 ? 1 : (i < 12 ? 2 : (i == 12 ? 3 : 4)));
      }
   }

   private boolean tollPlaza(JourneySimulation.Chunk c) {
      return this.expressway && !this.avenue && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 13;
   }

   private float footbridgeZ(JourneySimulation.Chunk c) {
      if (this.expressway
         && !this.avenue
         && c.terrain != JourneySimulation.Terrain.BRIDGE
         && c.terrain != JourneySimulation.Terrain.TUNNEL
         && this.district(c) != 2) {
         float z = (float)c.length - 24.0F;
         JourneySimulation.Station station = c.station();
         if (station != null && Math.abs(station.position - (c.start + z)) < 34.0) {
            return Float.NaN;
         } else {
            return c.terrain == JourneySimulation.Terrain.TOWN && Math.abs(z - (float)(c.stopLine() + 10.0 - c.start)) < 30.0F ? Float.NaN : z;
         }
      } else {
         return Float.NaN;
      }
   }

   private void median(float from, float to, int district, long seed) {
      if (!(to - from < 0.5F)) {
         if (this.avenue) {
            this.avenueMedian(from, to, seed, district == 1 || district == 3);
         } else {
            float mid = (from + to) * 0.5F;
            float len = to - from;
            if (district == 2) {
               this.box("b9baa9", 0.0F, 0.2F, mid, 1.5F, 0.36F, len);
               this.box("5a8a48", 0.0F, 0.36F, mid, 1.14F, 0.08F, len);

               for (float z = (float)Math.ceil(from / 5.0F) * 5.0F; z < to; z += 5.0F) {
                  long s = seed + (long)z * 31L;
                  if (Math.floorMod((long)z, 36) != 0) {
                     if (Math.floorMod((long)z, 20) == 10) {
                        this.palm(0.0F, z, s);
                     } else {
                        this.put(
                           this.world,
                           false,
                           "sphere",
                           JourneySimulation.noise(s) < 0.5 ? "3f7a3a" : "4f8a42",
                           0.0F,
                           0.85F,
                           z,
                           1.25F,
                           1.0F,
                           1.6F,
                           0.0F,
                           0.0F,
                           false
                        );
                     }
                  }
               }
            } else if (district == 3) {
               this.box("d4d6cf", 0.0F, 0.6F, mid, 0.5F, 0.95F, len);
            } else {
               this.bandedBarrier(0.0F, from, to, 0.55F, 0.95F, 0.13F);
            }
         }
      }
   }

   private void tower(float x, float z, float w, float d, int floors, long seed) {
      String[] glass = new String[]{"3f6680", "4a7a8c", "2f5068", "58808a", "3a4f6b", "6b8794"};
      String tint = glass[(int)(JourneySimulation.noise(seed + 1L) * glass.length)];
      String stone = JourneySimulation.noise(seed + 2L) < 0.5 ? "d9dcd8" : "c9c2b2";
      this.box(stone, x, 3.6F, z, w + 1.6F, 7.2F, d + 1.6F);
      this.put(this.world, false, "pane", "2c3a44", x, 2.2F, z, w + 1.7F, 3.0F, d + 1.7F, 0.0F, 0.0F, false);
      float y = 7.2F;

      for (int f = 0; f < floors; f++) {
         boolean lit = JourneySimulation.noise(seed + f * 13L + 5L) < 0.3;
         this.put(this.world, false, lit ? "glass" : "pane", tint, x, y + 1.25F, z, w, 2.5F, d, 0.0F, 0.0F, false);
         this.box(stone, x, y + 2.95F, z, w + 0.25F, 0.9F, d + 0.25F);
         y += 3.4F;
      }

      this.box(stone, x, y + 0.5F, z, w + 0.5F, 1.0F, d + 0.5F);
      this.box("8c9296", x, y + 2.2F, z, w * 0.5F, 2.4F, d * 0.5F);
      if (JourneySimulation.noise(seed + 9L) < 0.5) {
         this.box("5a6064", x, y + 7.0F, z, 0.3F, 7.0F, 0.3F);
      }
   }

   private void tollPlazaAt(float z) {
      float half = 14.700001F;
      this.box("eceeea", 0.0F, 7.3F, z, half * 2.0F, 0.45F, 15.0F);

      for (int edge : new int[]{-1, 1}) {
         this.box("2f7d58", 0.0F, 7.0F, z + edge * 7.5F, half * 2.0F, 0.9F, 0.22F);
         this.box("e0b63a", 0.0F, 6.5F, z + edge * 7.52F, half * 2.0F, 0.14F, 0.2F);
      }

      for (float x : new float[]{-12.2F, -7.73F, -4.17F, 0.0F, 4.17F, 7.73F, 12.2F}) {
         this.box("c9ccca", x, 3.6F, z, 0.4F, 7.2F, 0.4F);
         boolean lane = Math.abs(x) > 1.0F && Math.abs(x) < 11.3F;
         if (Math.abs(x) > 1.0F) {
            this.box("b9baa9", x, 0.26F, z, 0.9F, 0.3F, 9.5F);

            for (int end : new int[]{-1, 1}) {
               this.box("1f2123", x, 0.5F, z + end * 4.4F, 0.9F, 0.75F, 0.5F);
               this.box("e0b63a", x, 0.5F, z + end * 3.9F, 0.9F, 0.75F, 0.5F);
            }
         }

         if (lane) {
            this.box("dfe2dd", x, 1.55F, z, 0.8F, 2.3F, 2.6F);
            this.put(this.world, false, "pane", "2f3b44", x, 1.9F, z, 0.84F, 0.7F, 2.1F, 0.0F, 0.0F, false);
            this.box("2f7d58", x, 2.78F, z, 0.9F, 0.16F, 2.8F);
            this.put(
               this.world, false, "sphere", "7fe39a", x + (x > 0.0F ? 1.77F : -1.77F), 6.75F, z + (x > 0.0F ? -7.7F : 7.7F), 0.5F, 0.5F, 0.2F, 0.0F, 0.0F, true
            );
         }
      }

      for (int side : new int[]{-1, 1}) {
         this.recordLampPool(side * 5.95F, 0.215F, z, 14.0F, false);
      }
   }

   private void cableStays(float mid, float len) {
      int legSteps = 8;

      for (int side : new int[]{-1, 1}) {
         this.box("b7b9b2", side * 14.2F, -2.4F, mid, 3.2F, 4.6F, 4.8F);
         this.recordLampPool(side * 7.2F, 0.215F, mid, 9.0F, true);

         for (int s = 0; s < legSteps; s++) {
            float t0 = (float)s / legSteps;
            float t1 = (float)(s + 1) / legSteps;
            float x0 = side * (14.0F * (float)Math.pow(1.0F - t0, 1.18));
            float x1 = side * (14.0F * (float)Math.pow(1.0F - t1, 1.18));
            float y0 = -1.2F + 50.2F * t0;
            float y1 = -1.2F + 50.2F * t1;
            float thick = 2.05F - 0.85F * ((t0 + t1) * 0.5F);
            this.segment(this.world, false, "box", "eef0ec", x0, y0, mid, x1, y1, mid, thick);
            if (s >= 1 && s <= 6) {
               float lx0 = x0 - side * (thick * 0.52F);
               float lx1 = x1 - side * (thick * 0.52F);
               this.segment(this.world, false, "box", "7ce8ff", lx0, y0, mid - 0.92F, lx1, y1, mid - 0.92F, 0.24F, true);
               this.segment(this.world, false, "box", "7ce8ff", lx0, y0, mid + 0.92F, lx1, y1, mid + 0.92F, 0.24F, true);
            }
         }
      }

      this.box("dfe2dd", 0.0F, 26.0F, mid, 12.0F, 1.1F, 1.6F);
      this.box("dfe2dd", 0.0F, 51.0F, mid, 1.9F, 4.2F, 2.6F);
      this.put(this.world, false, "sphere", "9ef0ff", 0.0F, 53.3F, mid, 0.8F, 0.8F, 0.8F, 0.0F, 0.0F, true);
      int stays = Math.min(10, (int)((len * 0.5F - 6.0F) / 7.5F));

      for (int k = 1; k <= stays; k++) {
         float yAnchor = 46.5F - k * 2.15F;
         float tAnchor = MathUtils.clamp((yAnchor + 1.2F) / 50.2F, 0.0F, 1.0F);
         float xLeg = 14.0F * (float)Math.pow(1.0F - tAnchor, 1.18);

         for (int dir : new int[]{-1, 1}) {
            float zDeck = mid + dir * (7.0F + k * 7.2F);

            for (int side : new int[]{-1, 1}) {
               this.segment(this.world, false, "cylinder", "f5f6f2", side * xLeg, yAnchor, mid + dir * 0.65F, side * 12.05F, 1.1F, zDeck, 0.11F);
               this.box("dfe2dd", side * 12.05F, 0.98F, zDeck, 0.55F, 0.42F, 0.75F);
            }
         }
      }

      for (int dir : new int[]{-1, 1}) {
         for (int side : new int[]{-1, 1}) {
            this.recordLampPool(side * 3.4F, 0.215F, mid + dir * 18.0F, 11.5F, false);
         }
      }
   }

   private float busStopZ(JourneySimulation.Chunk c, int side) {
      double stop = this.expressway ? JourneySimulation.busStop(c, side) : Double.NaN;
      return Double.isNaN(stop) ? Float.NaN : (float)(stop - c.start);
   }

   private boolean nearBusStop(JourneySimulation.Chunk c, int side, float z, float clearance) {
      float stop = this.busStopZ(c, side);
      return !Float.isNaN(stop) && Math.abs(z - stop) < clearance;
   }

   private float nightStandZ(JourneySimulation.Chunk c) {
      int district = this.district(c);
      return c.terrain == JourneySimulation.Terrain.COUNTRY && district != 2 && !this.tollPlaza(c) ? (float)c.length * 0.5F : Float.NaN;
   }

   private void busShelter(float z, int side, long seed) {
      float x = side * 13.05F;
      String roof = this.avenue ? "5d6367" : (JourneySimulation.noise(seed + 3L) < 0.5 ? "2b5494" : "2f7d58");
      this.box(roof, x, 2.78F, z, 2.0F, 0.1F, 6.6F);
      this.box("dfe2dd", side * 13.96F, 1.55F, z, 0.08F, 2.3F, 6.4F);
      String[] ad = new String[]{"b8322b", "e3b53c", "1f4f8f", "e57b25"};
      this.box(ad[(int)(JourneySimulation.noise(seed + 5L) * ad.length)], side * 13.9F, 1.7F, z + 1.4F, 0.06F, 1.5F, 2.4F);

      for (float dz : new float[]{-3.1F, 3.1F}) {
         this.box("6d7375", side * 12.25F, 1.5F, z + dz, 0.09F, 2.5F, 0.09F);
         this.box("6d7375", side * 13.9F, 1.5F, z + dz, 0.09F, 2.5F, 0.09F);
      }

      this.box("8b6b45", side * 13.55F, 0.72F, z - 0.6F, 0.45F, 0.08F, 3.6F);

      for (float dz : new float[]{-2.2F, 1.0F}) {
         this.box("5d5f5c", side * 13.55F, 0.48F, z + dz, 0.4F, 0.44F, 0.1F);
      }

      this.box("6d7375", side * 12.0F, 1.75F, z + 4.4F, 0.08F, 3.0F, 0.08F);
      this.box("1f4f8f", side * 12.0F, 3.05F, z + 4.4F, 0.6F, 0.6F, 0.06F);
      this.box("f3efe2", side * 12.0F, 3.05F, z + 4.44F, 0.3F, 0.22F, 0.03F);
   }

   private void nightStand(float z, long seed) {
      float x = -13.0F;
      this.box("8b6b45", x, 0.78F, z, 1.0F, 0.08F, 2.0F);
      this.box("6d5335", x, 0.4F, z, 0.8F, 0.72F, 1.7F);
      this.box("2a2b2c", x, 0.92F, z + 0.45F, 0.7F, 0.22F, 0.8F);
      this.put(this.world, false, "glass", "e9a03c", x, 1.05F, z + 0.45F, 0.6F, 0.06F, 0.7F, 0.0F, 0.0F, false);
      this.box("5d5f5c", x - 0.4F, 1.25F, z - 0.8F, 0.06F, 2.5F, 0.06F);
      this.put(this.world, false, "glass", "f6d38a", x - 0.4F, 2.45F, z - 0.8F, 0.22F, 0.28F, 0.22F, 0.0F, 0.0F, false);
      this.box("c8392e", x, 2.55F, z, 1.9F, 0.08F, 2.6F);

      for (int k = 0; k < 3; k++) {
         this.box(k % 2 == 0 ? "d9a05a" : "b5722e", x + 0.1F, 0.88F, z - 0.2F - k * 0.28F, 0.5F, 0.1F, 0.2F);
      }
   }

   private void marketExtras(JourneySimulation.Chunk c) {
      if (!this.avenue && this.district(c) == 0 && c.terrain != JourneySimulation.Terrain.BRIDGE && c.terrain != JourneySimulation.Terrain.TUNNEL) {
         boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
         float junction = (float)(c.stopLine() + 10.0 - c.start);
         float bridge = this.footbridgeZ(c);
         String[] goods = new String[]{"d94a36", "e9c23f", "4c8c3f", "e98b2d", "7a4a2a", "efe7d2"};

         for (int j = 0; j < c.length / 4.6F; j++) {
            float z = 3.0F + j * 4.6F;
            long seed = c.seed + j * 389L;
            if ((!town || !(Math.abs(z - junction) < 15.0F)) && !(Math.abs(z - bridge) < 9.0F)) {
               for (int row = 0; row < 3; row++) {
                  int side = row == 2 ? -1 : 1;
                  float x = row == 0 ? 12.8F : (row == 1 ? 15.4F : -12.8F);
                  if (!(JourneySimulation.noise(seed + row * 17) > (row == 2 ? 0.5 : 0.72))
                     && (side <= 0 || !this.forecourtAt(c.start + z, 19.0))
                     && !this.nearBusStop(c, side, z, 6.5F)
                     && (side >= 0 || !(Math.abs(z - this.nightStandZ(c)) < 4.0F))
                     && (side <= 0 || !this.nearFareBay(c, z, row == 0 ? 12.5F : 4.5F))) {
                     float dz = (float)(JourneySimulation.noise(seed + row * 5 + 1L) - 0.5) * 1.6F;
                     if (JourneySimulation.noise(seed + row * 7 + 2L) < 0.6) {
                        this.traderPitch(x, z + dz, seed + row * 29);
                     } else {
                        this.box("b9a57c", x, 0.3F, z + dz, 1.5F, 0.05F, 1.9F);

                        for (int g = 0; g < 5; g++) {
                           this.put(
                              this.world,
                              false,
                              "sphere",
                              goods[(int)(JourneySimulation.noise(seed + g * 3 + row) * goods.length)],
                              x - 0.4F + g % 2 * 0.75F,
                              0.5F,
                              z + dz - 0.6F + g / 2 * 0.6F,
                              0.62F,
                              0.42F,
                              0.62F,
                              0.0F,
                              0.0F,
                              false
                           );
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void festiveExtras(JourneySimulation.Chunk c, float start, float end) {
      String[] bulb = new String[]{"ff5a4a", "ffd24a", "5ad06a", "5aa8ff", "ff8ad0", "fff2c0"};
      float bridge = this.footbridgeZ(c);
      if (!Float.isNaN(bridge)) {
         float span = 13.9F;
         int n = 0;

         for (float x = -span; x <= span; n++) {
            for (int edge : new int[]{-1, 1}) {
               this.put(
                  this.world,
                  false,
                  "sphere",
                  bulb[Math.floorMod(n + (edge > 0 ? 3 : 0), bulb.length)],
                  x,
                  7.5F,
                  bridge + edge * 1.32F,
                  0.2F,
                  0.2F,
                  0.2F,
                  0.0F,
                  0.0F,
                  true
               );
            }

            x++;
         }
      }

      if (c.terrain != JourneySimulation.Terrain.BRIDGE) {
         boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
         float junction = (float)(c.stopLine() + 10.0 - c.start);
         int first = (int)Math.ceil((c.start + start) / 36.0);

         for (int j = first; j * 36 < c.end(); j++) {
            float z = (float)(j * 36 - c.start);
            if ((!town || !(Math.abs(z - junction) < 9.0F)) && (!this.tollPlaza(c) || !(Math.abs(z - 36.0F) < 9.0F))) {
               for (int k = 0; k < 9; k++) {
                  this.put(
                     this.world,
                     false,
                     "sphere",
                     bulb[Math.floorMod(k + j, bulb.length)],
                     k % 2 == 0 ? 0.22F : -0.22F,
                     2.2F + k * 0.75F,
                     z,
                     0.2F,
                     0.2F,
                     0.2F,
                     0.0F,
                     0.0F,
                     true
                  );
               }

               this.put(this.world, false, "sphere", "fff2c0", 0.0F, 10.5F, z, 0.5F, 0.5F, 0.2F, 0.0F, 0.0F, true);

               for (int ray = 0; ray < 4; ray++) {
                  this.put(this.world, false, "box", "ffd24a", 0.0F, 10.5F, z, 1.5F, 0.1F, 0.08F, 0.0F, ray * 45, true);
               }
            }
         }
      }
   }

   private void utilityPole(float x, float z) {
      this.box("5f4f3c", x, 4.3F, z, 0.24F, 8.6F, 0.24F);
      this.box("5f4f3c", x, 8.1F, z, 1.9F, 0.12F, 0.12F);
      this.box("5f4f3c", x, 7.3F, z, 1.4F, 0.1F, 0.1F);

      for (int k = -1; k <= 1; k++) {
         this.box("c9c5b8", x + k * 0.8F, 8.24F, z, 0.09F, 0.16F, 0.09F);
      }
   }

   private void footbridge(float z, long seed) {
      float span = 13.9F;
      float deck = 6.2F;
      boolean green = JourneySimulation.noise(seed + 9L) < 0.4;
      String roof = green ? "3d8a55" : "2b5494";
      this.box("2c5fa6", 0.0F, deck, z, span * 2.0F, 0.3F, 2.6F);
      this.box(roof, 0.0F, deck + 2.75F, z, span * 2.0F + 0.6F, 0.1F, 3.2F);

      for (int edge : new int[]{-1, 1}) {
         this.box("2c5fa6", 0.0F, deck + 1.15F, z + edge * 1.25F, span * 2.0F, 0.09F, 0.09F);
         this.box("2c5fa6", 0.0F, deck + 0.62F, z + edge * 1.25F, span * 2.0F, 0.06F, 0.06F);

         for (float x = -span; x <= span + 0.01F; x += 2.4F) {
            this.box("2c5fa6", x, deck + 1.45F, z + edge * 1.25F, 0.08F, 2.6F, 0.08F);
         }

         if (edge < 0 && JourneySimulation.noise(seed + 13L) < 0.6) {
            String[] ad = new String[]{"b8322b", "e7e3d6", "1f4f8f", "e3b53c"};
            String c = ad[(int)(JourneySimulation.noise(seed + 15L) * ad.length)];
            this.box(c, -5.65F, deck + 0.75F, z + edge * 1.34F, 9.04F, 1.3F, 0.06F);
            this.box(c, 5.65F, deck + 0.75F, z + edge * 1.34F, 9.04F, 1.3F, 0.06F);
         }
      }

      for (float x : new float[]{0.0F, -12.6F, 12.6F}) {
         this.box("b3b1a6", x, deck * 0.5F, z, 0.55F, deck, 0.9F);
         this.box("b3b1a6", x, deck - 0.35F, z, 1.1F, 0.4F, 2.4F);
      }

      for (int side : new int[]{-1, 1}) {
         float x = side * (span + 0.2F);
         float run = 5.2F;
         float rise = deck * 0.5F;
         float pitch = -((float)Math.toDegrees(Math.atan2(rise, run)));
         float len = (float)Math.hypot(rise, run);
         this.slab("2c5fa6", x, deck - rise * 0.5F, z + 1.3F + run * 0.5F, 1.5F, 0.22F, len, -pitch);
         this.box("2c5fa6", x, rise, z + 1.3F + run + 0.8F, 1.5F, 0.22F, 1.6F);
         this.box("b3b1a6", x, rise * 0.5F, z + 1.3F + run + 0.8F, 0.4F, rise, 0.4F);
         this.slab("2c5fa6", x + side * 1.6F, rise * 0.5F, z + 1.3F + run * 0.5F, 1.5F, 0.22F, len, pitch);
         this.box("2c5fa6", x + side * 0.8F, rise, z + 1.3F + run + 0.8F, 3.1F, 0.22F, 1.6F);
         this.box("2c5fa6", x - side * 0.1F, deck, z + 0.2F, 2.2F, 0.3F, 2.6F);
      }
   }

   private void kitQuad(String slotKey, CityKit.SlotKind kind, int col, int row, float cx, float cy, float cz, float w, float h, float normalZ) {
      if (this.kit != null) {
         MeshBuilder g = new MeshBuilder();
         g.begin(25L, 4);
         if (this.kit.hasCustomMaterial(slotKey)) {
            this.kit.fullCell(g);
         } else {
            this.kit.cell(g, col, row);
         }

         float rx = normalZ < 0.0F ? -1.0F : 1.0F;
         float ox = cx - rx * w * 0.5F;
         this.q00.set(ox, cy - h * 0.5F, cz);
         this.q10.set(ox + rx * w, cy - h * 0.5F, cz);
         this.q11.set(this.q10.x, cy + h * 0.5F, cz);
         this.q01.set(ox, cy + h * 0.5F, cz);
         g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal.set(0.0F, 0.0F, normalZ < 0.0F ? -1.0F : 1.0F));
         Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, g.getNumVertices(), g.getNumIndices(), g.getAttributes());
         g.end(mesh);
         this.builder.begin();
         this.builder.part("slot", mesh, 4, this.kit.materialFor(kind, slotKey));
         Model model = this.builder.end();
         this.buildingModels.add(model);
         this.world.add(new ModelInstance(model));
      }
   }

   private void paintedCurb(float x, float from, float to, String a, String b) {
      int k = (int)Math.floor(from / 2.0F);

      for (int first = k; first * 2 < to; first++) {
         float s = Math.max(from, first * 2.0F);
         float e = Math.min(to, (first + 1) * 2.0F);
         if (e - s > 0.05F) {
            this.box(Math.floorMod(first, 2) == 0 ? a : b, x, 0.2F, (s + e) * 0.5F, 0.26F, 0.36F, e - s);
         }
      }
   }

   private void billboard(float x, float z, long seed) {
      String[] face = new String[]{"1f4f8f", "b8322b", "e3b53c", "2f7d58", "e7e3d6", "5b2d7a", "e57b25"};
      String a = face[(int)(JourneySimulation.noise(seed + 1L) * face.length)];
      String b = face[(int)(JourneySimulation.noise(seed + 2L) * face.length)];
      this.box("777d7e", x, 6.0F, z, 0.6F, 12.0F, 0.6F);
      this.box("2e3235", x, 13.4F, z, 9.6F, 5.0F, 0.5F);

      for (int k = -1; k <= 1; k++) {
         this.put(this.world, false, "glass", "f6e7b0", x + k * 2.8F, 16.12F, z - 0.52F, 0.48F, 0.14F, 0.48F, 0.0F, 0.0F, false);
      }

      if (this.kit != null) {
         String slotKey = "lagos:billboard:" + Math.floorMod(seed, 16);
         boolean useMainBoard = Math.floorMod(seed, 3L) == 0L;
         int col = useMainBoard ? 5 : Math.floorMod((int)seed, this.kit.shops);
         int row = useMainBoard ? this.kit.miscRow : this.kit.shopRow;

         for (int f : new int[]{-1, 1}) {
            this.kitQuad(slotKey, CityKit.SlotKind.BILLBOARD, col, row, x, 13.4F, z + f * 0.27F, 9.1F, 4.5F, f);
         }
      } else {
         for (int f : new int[]{-1, 1}) {
            this.box(a, x, 13.4F, z + f * 0.27F, 9.2F, 4.6F, 0.04F);
            this.box(b, x - 2.2F, 13.0F, z + f * 0.3F, 3.6F, 2.6F, 0.03F);
            this.box("f3efe2", x + 2.3F, 14.3F, z + f * 0.3F, 3.4F, 0.7F, 0.03F);
            this.box("f3efe2", x + 2.3F, 13.2F, z + f * 0.3F, 2.6F, 0.4F, 0.03F);
         }
      }

      this.buildingMediaBoards.add(new JourneyApplication.MediaBoard(x, 13.4F, z - 0.3F, 9.1F, 4.5F, 0));
   }

   private void bandedBarrierX(float z, float from, float to, float y) {
      for (int k = (int)Math.floor(from / 2.0F); k * 2 < to; k++) {
         this.box(Math.floorMod(k, 2) == 0 ? "1f2123" : "e4e2d8", k * 2 + 1, y + 0.45F, z, 2.0F, 0.9F, 0.35F);
      }
   }

   private void flyover(float z) {
      this.box("b3b1a6", 0.0F, 7.9F, z, 420.0F, 1.1F, 13.0F);

      for (int edge : new int[]{-1, 1}) {
         this.bandedBarrierX(z + edge * 6.3F, -150.0F, 150.0F, 8.45F);
      }

      float[] piers = new float[]{0.0F, -13.5F, 13.5F, -42.0F, 42.0F, -70.0F, 70.0F, -98.0F, 98.0F, -126.0F, 126.0F, -154.0F, 154.0F, -182.0F, 182.0F};

      for (float x : piers) {
         this.box("a9a79c", x, 7.1F, z, 1.8F, 0.7F, 10.5F);

         for (int edge : new int[]{-1, 1}) {
            this.box("a9a79c", x, 3.7F, z + edge * 3.6F, 1.3F, 7.4F, 1.3F);
         }
      }
   }

   private void expresswayChunk(JourneySimulation.Chunk c, float start, float end) {
      boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
      boolean lagoon = c.terrain == JourneySimulation.Terrain.BRIDGE;
      float junction = (float)(c.stopLine() + 10.0 - c.start);
      int district = this.district(c);
      boolean plaza = this.tollPlaza(c);
      boolean leafy = district == 2;
      if (town) {
         this.median(start, junction - 8.5F, district, c.seed);
         this.median(junction + 8.5F, end, district, c.seed + 1L);
      } else {
         this.median(start, end, district, c.seed);
      }

      float[] runs = town ? new float[]{start, junction - 6.0F, junction + 6.0F, end} : new float[]{start, end};

      for (int r = 0; r < runs.length; r += 2) {
         float a = runs[r];
         float b = runs[r + 1];
         float mid = (a + b) * 0.5F;
         float len = b - a;

         for (int side : new int[]{-1, 1}) {
            this.box(this.avenue ? "dedcc4" : "e0b63a", side * 10.95F, 0.19F, mid, 0.13F, 0.025F, len);
            this.box(this.avenue ? "e0b63a" : "dedcc4", side * 0.95F, 0.19F, mid, 0.11F, 0.025F, len);
         }
      }

      int first = (int)Math.ceil((c.start + start) / 9.0);

      for (int j = first; j * 9 < c.end(); j++) {
         float z = (float)(j * 9 - c.start);
         if (!town || !(Math.abs(z - junction) < 10.0F)) {
            for (float x : new float[]{4.17F, 7.73F}) {
               this.box("dedcc4", x, 0.19F, z, 0.13F, 0.025F, 3.0F);
               this.box("dedcc4", -x, 0.19F, z, 0.13F, 0.025F, 3.0F);
            }
         }
      }

      if (town) {
         float line = (float)(c.stopLine() - c.start);
         this.box("dedcc4", 5.95F, 0.19F, line, 10.3F, 0.025F, 0.32F);
         this.box("dedcc4", -5.95F, 0.19F, junction + 10.0F, 10.3F, 0.025F, 0.32F);
      }

      int lampFirst = (int)Math.ceil((c.start + start) / 36.0);

      for (int jx = lampFirst; jx * 36 < c.end(); jx++) {
         float z = (float)(jx * 36 - c.start);
         if ((!town || !(Math.abs(z - junction) < 9.0F))
            && (district != 3 || !(Math.abs(z - (start + end) * 0.5F) < 7.0F))
            && (!plaza || !(Math.abs(z - 36.0F) < 9.0F))
            && (!lagoon || this.avenue || district == 3)
            && (!this.avenue || !lagoon)) {
            this.medianLamp(z, c.seed + jx * 7L);
         }
      }

      if (lagoon && !this.avenue && district != 3) {
         int tmFirst = (int)Math.ceil((c.start + start) / 28.0);

         for (int jt = tmFirst; jt * 28 < c.end(); jt++) {
            float z = (float)(jt * 28 - c.start);
            if (Math.abs(z - 26.0F) > 6.0F || Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) != 6) {
               this.thirdMainlandLamp(z);
            }
         }

         if (Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 6) {
            this.lagosBridgeGantry(26.0F);
         }
      }

      if (lagoon && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 8) {
         this.harbourScenery(c, start, end);
      }

      if (this.airfield(c)) {
         this.airfieldScenery(c, start, end);
      }

      if (this.stadium(c)) {
         this.stadiumAt(this.stadiumZ(c), c.seed, (int)visit(c));
      }

      if (this.fork(c)) {
         this.forkAt(c);
      }

      float bay = this.fareBayZ(c);
      if (!Float.isNaN(bay)) {
         this.fareBay(bay);
      }

      if (lagoon && this.avenue) {
         this.riverCrossing(c, start, end, district);
      } else if (lagoon) {
         float mid = (start + end) * 0.5F;
         float len = end - start;
         this.surfaceBox("water", "5d8a93", 0.0F, -2.2F, mid, 900.0F, 0.1F, len);
         this.box("7d8672", 0.0F, -4.0F, mid, 900.0F, 1.0F, len);
         if (c.id == 0 || this.simulation.chunkAt(c.start - 0.01).terrain != JourneySimulation.Terrain.BRIDGE) {
            this.box("b7b18f", 0.0F, -1.9F, start + 1.5F, 900.0F, 3.6F, 3.0F);
         }

         if (this.simulation.chunkAt(c.end() + 0.01).terrain != JourneySimulation.Terrain.BRIDGE) {
            this.box("b7b18f", 0.0F, -1.9F, end - 1.5F, 900.0F, 3.6F, 3.0F);
         }

         this.box("a9aa9d", 0.0F, -0.42F, mid, 25.0F, 0.84F, len);
         if (district == 3) {
            for (int side : new int[]{-1, 1}) {
               this.box("d4d6cf", side * 12.05F, 0.4F, mid, 0.45F, 0.8F, len);
               this.box("8f979b", side * 12.05F, 1.15F, mid, 0.1F, 0.1F, len);
            }

            this.cableStays(mid, len);
         } else {
            for (int side : new int[]{-1, 1}) {
               this.bandedBarrier(side * 12.05F, start, end, 0.5F, 1.05F, 0.0F);
            }
         }

         for (float z = start + 11.0F; z < end; z += 22.0F) {
            for (float x : new float[]{-7.5F, 0.0F, 7.5F}) {
               this.box("97998d", x, -2.6F, z, 1.6F, 3.6F, 1.6F);
            }

            this.box("97998d", 0.0F, -1.0F, z, 23.6F, 0.5F, 2.2F);
         }

         if (district != 3) {
            this.distantSkyline(c, start, end);
         }
      } else {
         if (c.terrain == JourneySimulation.Terrain.TUNNEL) {
            int kind = this.simulation.interchange(c);
            if (kind == 1) {
               this.climbAt(c);
            } else if (kind == 2) {
               this.turnAt(c);
            } else if (this.avenue) {
               this.elevatedLine(60.0F);
            } else {
               this.flyover(60.0F);
            }
         }

         if (!Float.isNaN(this.streetFrom(c))) {
            this.streetTurnAt(c);
         }

         if (this.avenue && town) {
            this.crosswalks((float)(c.stopLine() - c.start));
         }

         if (this.avenue && district == 2) {
            this.surfaceBox("grass", "4f7743", 41.4F, -0.04F, (start + end) * 0.5F, 54.0F, 0.1F, end - start);
         }

         if (plaza) {
            this.tollPlazaAt(36.0F);
         }

         if (!town) {
            boolean nycBikeLane = this.avenue && this.simulation.interchange(c) != 2;

            for (int side : new int[]{-1, 1}) {
               float curbX = nycBikeLane && side < 0 ? -11.88F : side * 11.4800005F;
               if (side < 0 && this.simulation.interchange(c) == 2) {
                  float open = 38.0F;
                  float shut = (float)JourneySimulation.turnEnd() + 3.0F;
                  if (!this.avenue && district == 0) {
                     this.paintedCurb(curbX, start, open, "1f2123", "e4e2d8");
                     this.paintedCurb(curbX, shut, end, "1f2123", "e4e2d8");
                  } else if (!this.avenue && (district == 2 || district == 4)) {
                     this.paintedCurb(curbX, start, open, "2f7d58", "e8e6dc");
                     this.paintedCurb(curbX, shut, end, "2f7d58", "e8e6dc");
                  } else {
                     this.box("b9baa9", curbX, 0.2F, (start + open) * 0.5F, 0.26F, 0.36F, open - start);
                     this.box("b9baa9", curbX, 0.2F, (shut + end) * 0.5F, 0.26F, 0.36F, end - shut);
                  }
               } else if (!this.avenue && district == 0) {
                  this.paintedCurb(curbX, start, end, "1f2123", "e4e2d8");
               } else if (!this.avenue && (district == 2 || district == 4)) {
                  this.paintedCurb(curbX, start, end, "2f7d58", "e8e6dc");
               } else {
                  this.box("b9baa9", curbX, 0.2F, (start + end) * 0.5F, 0.26F, 0.36F, end - start);
               }
            }

            if (nycBikeLane) {
               float midBike = (start + end) * 0.5F;
               float lenBike = end - start;
               this.box("4e8c6f", -11.35F, 0.193F, midBike, 0.96F, 0.022F, lenBike);
               this.box("dedcc4", -10.82F, 0.194F, midBike, 0.12F, 0.022F, lenBike);

               for (float bz = (float)Math.ceil(start / 10.0F) * 10.0F + 2.0F; bz < end; bz += 10.0F) {
                  if (!this.nearBusStop(c, -1, bz, 7.0F) && !(Math.abs(bz - this.nightStandZ(c)) < 4.0F)) {
                     this.put(this.world, false, "cylinder", "e8e8e2", -10.85F, 0.56F, bz, 0.11F, 0.76F, 0.11F, 0.0F, 0.0F, false);
                     this.put(this.world, false, "cylinder", "4e8c6f", -10.85F, 0.84F, bz, 0.12F, 0.14F, 0.12F, 0.0F, 0.0F, false);
                  }
               }
            }
         }

         int poleFirst = (int)Math.ceil((c.start + start) / 30.0);

         for (int sidex : new int[]{-1, 1}) {
            if (this.avenue) {
               break;
            }

            float x = sidex * 14.200001F;

            for (int jxx = poleFirst; jxx * 30 < c.end(); jxx++) {
               float z = (float)(jxx * 30 - c.start) + 7.0F;
               if ((!town || !(Math.abs(z - junction) < 9.0F))
                  && (sidex <= 0 || !this.forecourtAt(c.start + z, 19.0))
                  && (sidex >= 0 || !this.fork(c) || !(z > 75.0F))
                  && !leafy
                  && (!plaza || !(Math.abs(z - 36.0F) < 11.0F))
                  && !this.nearBusStop(c, sidex, z, 4.6F)
                  && (sidex <= 0 || !this.nearFareBay(c, z, 10.0F))) {
                  this.utilityPole(x, z);
               }
            }

            if (!leafy) {
               for (int k = -1; k <= 1; k++) {
                  this.box("2a2b2c", x + k * 0.8F, 8.34F, (start + end) * 0.5F, 0.035F, 0.035F, end - start);
               }

               this.box("2a2b2c", x - 0.55F, 7.42F, (start + end) * 0.5F, 0.035F, 0.035F, end - start);
            }
         }

         for (int jxxx = 0; !this.avenue && jxxx < c.length / 13.0; jxxx++) {
            long seed = c.seed + jxxx * 173L;
            float z = 6 + jxxx * 13 + (float)JourneySimulation.noise(seed + 9L) * 5.0F;

            for (int sidex : new int[]{-1, 1}) {
               if (!(JourneySimulation.noise(seed + sidex * 5 + 11L) > (leafy ? (sidex < 0 ? 0.3 : 0.5) : (sidex < 0 ? 0.42 : 0.2)))
                  && (!plaza || !(Math.abs(z - 36.0F) < 11.0F))
                  && !this.nearBusStop(c, sidex, z, 6.0F)
                  && (sidex >= 0 || !(Math.abs(z - this.nightStandZ(c)) < 3.0F))
                  && (sidex <= 0 || !this.nearFareBay(c, z, 11.0F))
                  && (!town || !(Math.abs(z - junction) < 12.0F))
                  && !(Math.abs(z - ((float)c.length - 24.0F)) < 9.0F)
                  && (sidex <= 0 || !this.forecourtAt(c.start + z, 20.0))
                  && (sidex >= 0 || !this.fork(c) || !(z > 75.0F))
                  && !this.gapAt(c, z, 12.0F, sidex)) {
                  this.palm(sidex * 12.55F, z, seed + sidex * 3);
               }
            }
         }

         float bridgeAt = this.footbridgeZ(c);
         if (!Float.isNaN(bridgeAt)) {
            this.footbridge(bridgeAt, c.seed);
         }

         for (int jxxx = 0; !this.avenue && !this.airfield(c) && !this.stadium(c) && !this.fork(c) && !this.forkBefore(c) && jxxx < c.length / 95.0; jxxx++) {
            float z = 30 + jxxx * 95 + (float)JourneySimulation.noise(c.seed + jxxx * 41L + 3L) * 20.0F;
            if (!(z > c.length - 6.0)
               && (!town || !(Math.abs(z - junction) < 24.0F))
               && !(Math.abs(z - bridgeAt) < 16.0F)
               && !this.gapAt(c, z, 30.0F, -1)
               && !leafy
               && (!plaza || !(Math.abs(z - 36.0F) < 22.0F))) {
               this.billboard(-15.9F, z, c.seed + jxxx * 97L);
            }
         }

         for (JourneySimulation.Station station : this.nearbyStations) {
            if (station.chunkId == c.id) {
               this.box("d0c4a3", 12.2F, 0.03F, (float)(station.position - c.start), 2.2F, 0.2F, 30.0F);
            }
         }

         for (int sidexx : new int[]{-1, 1}) {
            float stop = this.busStopZ(c, sidexx);
            if (!Float.isNaN(stop)) {
               this.busShelter(stop, sidexx, c.seed + sidexx);
            }
         }

         float stand = this.nightStandZ(c);
         if (!Float.isNaN(stand) && (!this.fork(c) || !(stand > 72.0F))) {
            if (this.avenue) {
               this.foodCart(-13.0F, stand, c.seed);
            } else {
               this.nightStand(stand, c.seed);
            }
         }
      }
   }

   private void avenueRoof(float w, float d, float top, int floors, long seed) {
      float roofY = top + this.kit.parapetHeight - 0.34F;
      if (JourneySimulation.noise(seed + 67L) < 0.7) {
         this.box("6f6a62", -w * 0.22F, roofY + 1.1F, -d * 0.15F, 2.6F, 2.2F, 3.0F);
      }

      if (floors >= 3 && JourneySimulation.noise(seed + 61L) < 0.62) {
         float tx = w * 0.14F + (float)(JourneySimulation.noise(seed + 62L) - 0.5) * w * 0.3F;
         float tz = d * 0.2F;

         for (int a = -1; a <= 1; a += 2) {
            for (int b = -1; b <= 1; b += 2) {
               this.box("3b3e40", tx + a * 0.75F, roofY + 1.3F, tz + b * 0.75F, 0.12F, 2.6F, 0.12F);
            }
         }

         this.box("3b3e40", tx, roofY + 2.55F, tz, 1.9F, 0.1F, 1.9F);
         this.put(this.world, false, "cylinder", "7a5638", tx, roofY + 3.9F, tz, 2.3F, 2.6F, 2.3F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cone", "4b3a2c", tx, roofY + 5.55F, tz, 2.5F, 0.75F, 2.5F, 0.0F, 0.0F, false);
      }

      for (int k = 0; k < 2; k++) {
         if (JourneySimulation.noise(seed + k * 7 + 69L) < 0.5) {
            this.box("9a9d9b", (float)(JourneySimulation.noise(seed + k * 5 + 70L) - 0.5) * w * 0.6F, roofY + 0.45F, -d * 0.3F + k * d * 0.5F, 1.4F, 0.9F, 1.0F);
         }
      }
   }

   private void setbackTower(float x, float z, float w, float d, int floors, long seed, float yaw) {
      int[] schemes = new int[]{4, 3, 5, 4, 1};
      int scheme = schemes[(int)(JourneySimulation.noise(seed + 81L) * schemes.length)];
      int low = Math.max(4, Math.round(floors * 0.5F));
      int mid = Math.max(low + 2, Math.round(floors * 0.8F));
      this.blockScheme = scheme;
      this.blockBare = true;
      this.cityBlock(x, z, w, d, low, seed, yaw, true);
      this.blockScheme = scheme;
      this.blockBare = true;
      this.cityBlock(x, z, w * 0.74F, d * 0.74F, mid, seed + 5L, yaw, false);
      this.blockScheme = scheme;
      this.blockBare = true;
      this.cityBlock(x, z, w * 0.5F, d * 0.5F, floors, seed + 9L, yaw, false);
      float top = this.kit.groundHeight + (floors - 1) * this.kit.floorHeight + this.kit.parapetHeight;
      String stone = scheme == 1 ? "7d5646" : (scheme == 3 ? "c4a880" : "c9c4b6");
      this.box(stone, x, top + 1.4F, z, d * 0.3F, 2.8F, w * 0.3F);
      double crown = JourneySimulation.noise(seed + 83L);
      if (crown < 0.4) {
         this.box(stone, x, top + 4.0F, z, d * 0.16F, 2.4F, w * 0.16F);
         this.box("7f8a86", x, top + 10.0F, z, 0.45F, 10.0F, 0.45F);
      } else if (crown < 0.7) {
         this.put(this.world, false, "cone", "6f8f80", x, top + 5.2F, z, d * 0.3F, 4.8F, w * 0.3F, 0.0F, 0.0F, false);
      } else {
         this.avenueTank(x, top + 2.8F, z);
      }
   }

   private void avenueTank(float x, float y, float z) {
      this.put(this.world, false, "cylinder", "7a5638", x, y + 1.5F, z, 2.6F, 3.0F, 2.6F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cone", "4b3a2c", x, y + 3.4F, z, 2.8F, 0.8F, 2.8F, 0.0F, 0.0F, false);
   }

   private void backdropTower(float x, float z, float w, float h, long seed) {
      String[] tone = new String[]{"8d959b", "9a9c98", "7f8b96", "a7a295", "8a9199", "b0aca0"};
      String c = tone[(int)(JourneySimulation.noise(seed + 5L) * tone.length)];
      this.box(c, x, h * 0.5F, z, w, h, w * 0.9F);
      float face = x > 0.0F ? x - w * 0.5F - 0.06F : x + w * 0.5F + 0.06F;

      for (float y = 7.0F; y < h - 4.0F; y += 7.5F) {
         this.put(
            this.world,
            false,
            JourneySimulation.noise(seed + (long)y * 3L + 7L) < 0.35 ? "glass" : "pane",
            "34495a",
            face,
            y,
            z,
            0.1F,
            3.4F,
            w * 0.8F,
            0.0F,
            0.0F,
            false
         );
      }

      if (JourneySimulation.noise(seed + 9L) < 0.5) {
         this.box(c, x, h + 2.5F, z, w * 0.55F, 5.0F, w * 0.5F);
         if (h > 70.0F) {
            this.box("70787c", x, h + 11.0F, z, 0.5F, 12.0F, 0.5F);
         }
      }
   }

   private void ledSign(float faceX, int side, float y, float z, float wide, float high, long seed) {
      String[] glow = new String[]{"ff3b5c", "ffd23f", "3ad6ff", "7cff6b", "ff7a1a", "c15cff", "f4f6ff"};
      String a = glow[(int)(JourneySimulation.noise(seed + 1L) * glow.length)];
      String b = glow[(int)(JourneySimulation.noise(seed + 2L) * glow.length)];
      float out = faceX - side * 0.25F;
      this.box("1b1d20", out, y, z, 0.4F, high + 0.5F, wide + 0.5F);
      this.put(this.world, false, "box", a, out - side * 0.22F, y, z, 0.06F, high, wide, 0.0F, 0.0F, true);
      this.put(this.world, false, "box", b, out - side * 0.26F, y + high * 0.12F, z - wide * 0.2F, 0.05F, high * 0.5F, wide * 0.42F, 0.0F, 0.0F, true);
      this.put(this.world, false, "box", "f4f6ff", out - side * 0.26F, y - high * 0.3F, z + wide * 0.18F, 0.05F, high * 0.16F, wide * 0.5F, 0.0F, 0.0F, true);
      this.buildingMediaBoards.add(new JourneyApplication.MediaBoard(out - side * 0.29F, y, z, wide, high, -side));
   }

   private void printedBoard(float faceX, int side, float y, float z, float size, int cell) {
      float out = faceX - side * 0.3F;
      this.box("1b1d20", out, y, z, 0.35F, size + 0.5F, size + 0.5F);

      for (int k = -1; k <= 1; k++) {
         this.put(this.world, false, "glass", "f6e7b0", out - side * 0.5F, y + size * 0.5F + 0.35F, z + k * size * 0.3F, 0.5F, 0.14F, 0.5F, 0.0F, 0.0F, false);
      }

      String slotKey = "nyc:billboard:" + cell;
      MeshBuilder g = new MeshBuilder();
      g.begin(25L, 4);
      if (this.kit.hasCustomMaterial(slotKey)) {
         this.kit.fullCell(g);
         this.q00.set(0.0F, y - size * 0.5F, -side * size * 0.5F);
         this.q10.set(0.0F, y - size * 0.5F, side * size * 0.5F);
         this.q11.set(0.0F, y + size * 0.5F, side * size * 0.5F);
         this.q01.set(0.0F, y + size * 0.5F, -side * size * 0.5F);
         g.rect(this.q00, this.q10, this.q11, this.q01, this.qNormal.set(-side, 0.0F, 0.0F));
      } else {
         this.facade(g, cell, this.kit.miscRow, 0.0F, y - size * 0.5F, -side * size * 0.5F, 0.0F, side, size, size);
      }

      Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, g.getNumVertices(), g.getNumIndices(), g.getAttributes());
      g.end(mesh);
      this.builder.begin();
      this.builder.part("board", mesh, 4, this.kit.materialFor(CityKit.SlotKind.BILLBOARD, slotKey));
      Model board = this.builder.end();
      this.buildingModels.add(board);
      ModelInstance placed = new ModelInstance(board);
      placed.transform.setToTranslation(out - side * 0.2F, 0.0F, z);
      this.world.add(placed);
      this.buildingMediaBoards.add(new JourneyApplication.MediaBoard(out - side * 0.24F, y, z, size, size, -side));
   }

   private void foodCart(float x, float z, long seed) {
      String[][] brolly = new String[][]{{"e3b53c", "2f6fae"}, {"c8392e", "ece6d2"}, {"2f6fae", "ece6d2"}, {"3d8a55", "e3b53c"}};
      String[] pair = brolly[(int)(JourneySimulation.noise(seed) * brolly.length)];
      this.box("c5c9cb", x, 0.95F, z, 0.95F, 0.9F, 1.7F);
      this.box("8d9396", x, 1.42F, z, 1.0F, 0.05F, 1.8F);
      this.box("2a2c2e", x, 0.4F, z - 0.55F, 0.9F, 0.5F, 0.12F);
      this.box("2a2c2e", x, 0.4F, z + 0.55F, 0.9F, 0.5F, 0.12F);
      this.box("5d5f5c", x, 1.9F, z, 0.06F, 2.2F, 0.06F);
      this.put(this.world, false, "cone", pair[0], x, 3.05F, z, 2.5F, 0.6F, 2.5F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", pair[1], x, 2.74F, z, 2.52F, 0.06F, 2.52F, 0.0F, 0.0F, false);
      this.put(this.world, false, "glass", "f6d38a", x + 0.1F, 1.62F, z - 0.5F, 0.16F, 0.2F, 0.16F, 0.0F, 0.0F, false);

      for (int k = 0; k < 3; k++) {
         this.box(k % 2 == 0 ? "d9a05a" : "b3302a", x, 1.5F, z + 0.2F + k * 0.25F, 0.5F, 0.12F, 0.18F);
      }
   }

   private void streetFurniture(JourneySimulation.Chunk c, int side, float z, long seed, int district, boolean near) {
      float kx = side * 6.72F;
      boolean leafy = district == 2;
      if (!near || !this.nearFareBay(c, z, 18.0F)) {
         for (int k = 0; k < 2; k++) {
            if ((!near || leafy || k != 1) && !(JourneySimulation.noise(seed + k * 31 + 201L) > (near ? 0.6 : 0.86))) {
               float tz = z - 4.5F + k * 9;
               if (!this.nearBusStop(c, side, tz, 5.5F) && (side >= 0 || !(Math.abs(tz - this.nightStandZ(c)) < 3.5F))) {
                  this.box("4f4a40", kx, 0.27F, tz, 1.1F, 0.04F, 1.6F);
                  this.tree(
                     kx, tz, near ? 0.55F : (leafy ? 0.78F : 0.6F + (float)JourneySimulation.noise(seed + k * 7 + 203L) * 0.16F), false, seed + k * 19 + 205L
                  );
               }
            }
         }

         if (!this.nearBusStop(c, side, z, 8.0F)) {
            this.put(this.world, false, "cylinder", "b3302a", kx, 0.62F, z + 1.4F, 0.26F, 0.68F, 0.26F, 0.0F, 0.0F, false);
            this.put(this.world, false, "sphere", "b3302a", kx, 0.98F, z + 1.4F, 0.3F, 0.2F, 0.3F, 0.0F, 0.0F, false);
            if (JourneySimulation.noise(seed + 211L) < 0.3) {
               this.box("23478f", kx, 0.86F, z - 1.2F, 0.62F, 1.15F, 0.62F);
               this.put(this.world, false, "cylinder", "23478f", kx, 1.42F, z - 1.2F, 0.62F, 0.3F, 0.62F, 0.0F, 90.0F, false);
            }

            if (JourneySimulation.noise(seed + 213L) < 0.55) {
               this.put(this.world, false, "cylinder", "33473d", kx, 0.72F, z + 7.4F, 0.56F, 0.9F, 0.56F, 0.0F, 0.0F, false);
            }

            if (!leafy && JourneySimulation.noise(seed + 215L) < (near ? 0.3 : 0.16) && (side >= 0 || !(Math.abs(z - this.nightStandZ(c)) < 12.0F))) {
               this.foodCart(side * 6.85F, z - 7.2F, seed + 217L);
            }
         }
      }
   }

   private void parkSide(float z, long seed) {
      this.surfaceBox("paving", "b4b3ab", 9.75F, 0.1F, z, 2.1F, 0.24F, 18.0F);
      this.box("978d7b", 10.95F, 0.62F, z, 0.55F, 1.0F, 18.0F);
      this.box("aba18d", 10.95F, 1.15F, z, 0.72F, 0.1F, 18.0F);
      this.surfaceBox("grass", "4f7743", 33.0F, -0.01F, z, 43.0F, 0.1F, 18.0F);
      this.surfaceBox("paving", "cdc4a8", 13.2F, 0.02F, z, 2.6F, 0.08F, 18.0F);

      for (int k = 0; k < 5; k++) {
         long s = seed + k * 61L;
         if (!(JourneySimulation.noise(s + 1L) > 0.8)) {
            float tx = 16.0F + (float)JourneySimulation.noise(s + 2L) * 27.0F;
            float tz = z - 8.0F + (float)JourneySimulation.noise(s + 3L) * 16.0F;
            this.tree(tx, tz, 0.8F + (float)JourneySimulation.noise(s + 4L) * 0.45F, JourneySimulation.noise(s + 5L) < 0.12, s);
         }
      }

      if (JourneySimulation.noise(seed + 71L) < 0.55) {
         this.box("2b2f2c", 11.9F, 1.9F, z + 5.0F, 0.12F, 3.8F, 0.12F);
         this.put(this.world, false, "sphere", "f1d49b", 11.9F, 3.95F, z + 5.0F, 0.5F, 0.55F, 0.5F, 0.0F, 0.0F, true);
      }

      if (JourneySimulation.noise(seed + 73L) < 0.6) {
         this.bench(15.1F, z - 3.0F, 90.0F);
      }

      if (JourneySimulation.noise(seed + 75L) < 0.3) {
         for (int kx = 0; kx < 3; kx++) {
            this.put(
               this.world,
               false,
               "sphere",
               kx % 2 == 0 ? "8b8a82" : "7a7972",
               21.0F + kx * 1.8F,
               0.3F,
               z + 2.0F + kx * 0.9F,
               3.2F - kx * 0.6F,
               1.5F - kx * 0.3F,
               2.6F,
               kx * 40,
               0.0F,
               false
            );
         }
      }

      if (JourneySimulation.noise(seed + 77L) < 0.16) {
         this.surfaceBox("water", "5d8a93", 36.0F, 0.02F, z, 13.0F, 0.08F, 15.0F);
      }
   }

   private boolean avenueFrontage(JourneySimulation.Chunk c, int side, float z, long seed) {
      boolean near = side > 0;
      int district = this.district(c);
      float yaw = side > 0 ? 90.0F : -90.0F;
      this.streetFurniture(c, side, z, seed, district, near);
      if (district == 2 && near) {
         this.parkSide(z, seed);
         return true;
      } else {
         float front = near ? 12.6F : 10.3F;
         this.surfaceBox("paving", "b4b3ab", side * (8.95F + front) * 0.5F, 0.1F, z, front - 8.95F + 0.5F, 0.24F, 18.0F);
         boolean corner = c.terrain == JourneySimulation.Terrain.TOWN && Math.abs(c.start + z - (c.stopLine() + 10.0)) < 38.0;
         float d = 11.0F + (float)JourneySimulation.noise(seed + 34L) * 4.5F;
         double pick = JourneySimulation.noise(seed + 61L);
         if (district == 2) {
            int[] schemes = new int[]{2, 2, 0, 4, 1};

            for (int k = 0; k < 2; k++) {
               long s = seed + k * 37L;
               this.blockScheme = schemes[(int)(JourneySimulation.noise(s + 3L) * schemes.length)];
               this.blockStoops = true;
               this.cityBlock(side * (front + 1.3F + d * 0.5F), z - 4.4F + k * 8.8F, 8.6F, d, 4 + (int)(JourneySimulation.noise(s + 57L) * 2.0), s, yaw, false);
            }

            if (!corner && JourneySimulation.noise(seed + 63L) < 0.7) {
               this.blockScheme = JourneySimulation.noise(seed + 64L) < 0.5 ? 4 : 3;
               this.cityBlock(side * (front + d + 10.0F + 7.0F), z, 16.5F, 14.0F, 9 + (int)(JourneySimulation.noise(seed + 65L) * 8.0), seed + 7L, yaw, false);
            }

            return true;
         } else {
            int floors = 1;
            if (near) {
               if (pick < (district == 4 ? 0.3 : 0.12)) {
                  this.surfaceBox("paving", "c4c3b8", side * (front + 7.0F), 0.1F, z, 14.0F, 0.24F, 18.0F);
                  this.planter(side * (front + 2.5F), z - 5.0F, seed + 3L);
                  this.planter(side * (front + 2.5F), z + 5.0F, seed + 4L);
                  this.bench(side * (front + 5.0F), z, 90.0F);
                  this.tree(side * (front + 8.5F), z - 3.0F, 0.7F, false, seed + 5L);
                  this.tree(side * (front + 8.5F), z + 4.0F, 0.62F, false, seed + 6L);
                  this.foodCart(side * (front + 1.2F), z + 1.0F, seed + 8L);
               } else {
                  float bayZ = this.fareBayZ(c);
                  boolean low = !Float.isNaN(bayZ) && z > bayZ - 40.0F && z < bayZ + 14.0F;
                  floors = !low && !(JourneySimulation.noise(seed + 57L) < 0.3) ? 2 : 1;
                  this.blockBare = low;
                  this.cityBlock(side * (front + d * 0.5F), z, 17.4F, d, floors, seed, yaw, true);
                  if (JourneySimulation.noise(seed + 91L) < 0.12) {
                     this.box("2f4a3a", side * (front - 0.75F), 1.25F, z + 6.0F, 1.3F, 2.5F, 2.6F);
                     this.box("26382e", side * (front - 0.75F), 2.62F, z + 6.0F, 1.7F, 0.14F, 3.0F);
                     this.put(this.world, false, "glass", "f6d38a", side * (front - 1.42F), 1.6F, z + 6.0F, 0.05F, 0.9F, 2.0F, 0.0F, 0.0F, false);
                  }
               }
            } else if (district == 4 && pick < 0.62) {
               float tw = 15.0F + (float)JourneySimulation.noise(seed + 63L) * 2.4F;
               float td = 12.0F + (float)JourneySimulation.noise(seed + 64L) * 4.0F;
               this.tower(side * (front + 0.6F + td * 0.5F), z, td, tw, 12 + (int)(JourneySimulation.noise(seed + 65L) * 20.0), seed);
            } else if (district == 0 && pick < 0.42) {
               this.setbackTower(side * (front + (d + 2.0F) * 0.5F), z, 16.8F, d + 2.0F, 13 + (int)(JourneySimulation.noise(seed + 65L) * 15.0), seed, yaw);
               floors = 5;
            } else {
               floors = district == 4 ? 5 + (int)(JourneySimulation.noise(seed + 57L) * 5.0) : 4 + (int)(JourneySimulation.noise(seed + 57L) * 4.0);
               if (district == 4) {
                  this.blockScheme = JourneySimulation.noise(seed + 58L) < 0.5 ? 4 : 5;
               }

               this.cityBlock(side * (front + d * 0.5F), z, 17.4F, d, floors, seed, yaw, true);
               if (JourneySimulation.noise(seed + 93L) < 0.13) {
                  for (float dz = -7.5F; dz <= 7.6F; dz += 3.0F) {
                     this.box("777d7e", side * 9.05F, 1.5F, z + dz, 0.08F, 3.0F, 0.08F);
                  }

                  this.box("5d4b35", side * 9.65F, 3.02F, z, 1.5F, 0.1F, 16.0F);
                  this.box("2f5d46", side * 8.95F, 3.55F, z, 0.1F, 1.0F, 16.0F);
               }
            }

            boolean bright = district == 0 && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 2;
            if (!near && district == 0 && floors >= 4) {
               double r = JourneySimulation.noise(seed + 95L);
               float sz = z + (float)(JourneySimulation.noise(seed + 96L) - 0.5) * 5.0F;
               int[] cells = new int[]{4, 6, 7};
               if (bright && r < 0.3) {
                  this.ledSign(side * front, side, 10.5F, sz, 7.0F, 5.0F, seed + 97L);
               } else if (r < (bright ? 0.95 : 0.3)) {
                  this.printedBoard(
                     side * front, side, bright ? 10.2F : 8.6F, sz, bright ? 7.6F : 6.2F, cells[(int)(JourneySimulation.noise(seed + 98L) * 3.0)]
                  );
               }
            }

            if (corner) {
               return true;
            } else {
               float depth = front + d + 5.0F;

               for (int row = 1; row <= 2; row++) {
                  long s = seed + row * 1009L;
                  if (near) {
                     float rw = 10.0F + (float)JourneySimulation.noise(s + 1L) * 6.5F;
                     float rd = 8.0F + (float)JourneySimulation.noise(s + 2L) * 5.0F;
                     if (JourneySimulation.noise(s + 3L) < 0.8) {
                        this.cityBlock(
                           side * (depth + rd * 0.5F),
                           z + (float)(JourneySimulation.noise(s + 4L) - 0.5) * (17.0F - rw),
                           rw,
                           rd,
                           1 + (int)(JourneySimulation.noise(s + 5L) * 2.0),
                           s,
                           JourneySimulation.noise(s + 6L) < 0.5 ? yaw : yaw + 180.0F,
                           false
                        );
                     }

                     depth += rd + 3.0F;
                  } else {
                     float w = 14.0F + (float)JourneySimulation.noise(s + 1L) * 5.0F;
                     float h = (district == 4 ? 55 : 34) + (float)Math.pow(JourneySimulation.noise(s + 2L), 1.6) * (district == 4 ? 95 : 80);
                     if (row == 1 && JourneySimulation.noise(s + 3L) < 0.85) {
                        int[] schemes = district == 4 ? new int[]{4, 5, 3} : new int[]{0, 1, 3, 4, 5};
                        this.blockScheme = schemes[(int)(JourneySimulation.noise(s + 8L) * schemes.length)];
                        this.blockBare = h > 48.0F;
                        this.cityBlock(
                           side * (depth + 7.5F),
                           z + (float)(JourneySimulation.noise(s + 4L) - 0.5) * 2.0F,
                           15.5F,
                           15.0F,
                           Math.max(7, Math.round(h / 3.2F * 0.62F)),
                           s,
                           yaw,
                           false
                        );
                     } else if (row == 2 && JourneySimulation.noise(s + 3L) < 0.85) {
                        this.backdropTower(side * (depth + w * 0.5F + 2.0F), z + (float)(JourneySimulation.noise(s + 4L) - 0.5) * 4.0F, w, h, s);
                     }

                     depth += row == 1 ? 19.0F : w + 7.0F;
                  }
               }

               return true;
            }
         }
      }
   }

   private void avenueMedian(float from, float to, long seed, boolean deck) {
      float mid = (from + to) * 0.5F;
      float len = to - from;
      if (deck) {
         this.box("d4d6cf", 0.0F, 0.6F, mid, 0.5F, 0.95F, len);
      } else {
         this.box("b9baa9", 0.0F, 0.2F, mid, 1.5F, 0.36F, len);
         this.box("4f4a40", 0.0F, 0.36F, mid, 1.14F, 0.06F, len);

         for (float z = (float)Math.ceil(from / 4.0F) * 4.0F; z < to; z += 4.0F) {
            long s = seed + (long)z * 31L;
            if (Math.floorMod((long)z, 36) != 0) {
               if (Math.floorMod((long)z, 24) == 12) {
                  this.put(this.world, false, "crown" + Math.floorMod(s, 4), "64845a", 0.0F, 2.4F, z, 2.3F, 2.2F, 2.3F, (float)(s % 360L), 0.0F, false);
               }

               if (Math.floorMod((long)z, 24) == 12) {
                  this.box("74634d", 0.0F, 1.0F, z, 0.16F, 1.6F, 0.16F);
               } else {
                  this.put(
                     this.world, false, "sphere", JourneySimulation.noise(s) < 0.5 ? "3f7a3a" : "4f8a42", 0.0F, 0.8F, z, 1.05F, 0.85F, 2.2F, 0.0F, 0.0F, false
                  );
               }
            }
         }
      }
   }

   private void crosswalks(float line) {
      float junction = line + 10.0F;

      for (float z : new float[]{line + 3.0F, line + 17.3F}) {
         for (float x = -10.55F; x < 11.0F; x++) {
            if (Math.abs(x) > 1.1F) {
               this.box("dedcc4", x, 0.19F, z, 0.62F, 0.025F, 2.6F);
            }
         }

         this.surfaceBox("paving", "c5c4b0", 0.0F, 0.14F, z, 1.5F, 0.28F, 3.2F);
         this.box("e0b63a", 0.0F, 0.5F, z + (z < junction ? -1.8F : 1.8F), 1.3F, 0.72F, 0.4F);
      }

      for (int side : new int[]{-1, 1}) {
         for (float z = junction - 5.1F; z < junction + 5.3F; z++) {
            this.box("dedcc4", side * 13.05F, 0.19F, z, 2.6F, 0.025F, 0.62F);
         }
      }
   }

   private float cableY(int lap, float z, float len) {
      float top = 39.0F;
      float low = 4.6F;
      float anchor = 1.6F;
      if (lap == 7) {
         float t = MathUtils.clamp((z - len * 0.5F) / ((len - 8.0F) * 0.5F), -1.0F, 1.0F);
         return low + (top - low) * t * t;
      } else {
         float t = MathUtils.clamp(lap == 6 ? z / (len + 4.0F) : (len - z) / (len + 4.0F), 0.0F, 1.0F);
         return anchor + (top - anchor) * (float)Math.pow(t, 1.7);
      }
   }

   private void bridgeTower(float z) {
      float outer = 14.0F;
      float top = 41.0F;
      float spring = 16.0F;
      float apex = 27.5F;
      float depth = 5.2F;

      for (float x : new float[]{-outer, 0.0F, outer}) {
         float w = x == 0.0F ? 1.5F : 3.0F;
         this.box("978d7b", x, (top + -15.0F - 1.0F) * 0.5F, z, w, top - -15.0F + 1.0F, depth);
         this.box("aba18d", x, -13.8F, z, w + 2.6F, 3.0F, depth + 3.2F);
         this.box("aba18d", x, spring, z, w + 0.5F, 0.7F, depth + 0.5F);
      }

      this.box("978d7b", 0.0F, (apex + top) * 0.5F, z, outer * 2.0F + 3.0F, top - apex, depth);
      this.box("aba18d", 0.0F, top + 0.45F, z, outer * 2.0F + 3.8F, 0.9F, depth + 0.8F);
      this.box("978d7b", 0.0F, top + 1.5F, z, outer * 2.0F + 2.2F, 1.2F, depth - 0.6F);
      float inner = 0.75F;
      float face = outer - 1.5F;
      float half = (face - inner) * 0.5F;
      int steps = 7;

      for (int s : new int[]{-1, 1}) {
         for (int k = 0; k < steps; k++) {
            float y0 = spring + (apex - spring) * k / steps;
            float y1 = spring + (apex - spring) * (k + 1) / steps;
            float fill = half * (float)Math.pow((k + 0.6F) / steps, 1.6);
            this.box("978d7b", s * (inner + fill * 0.5F), (y0 + y1) * 0.5F, z, fill, y1 - y0 + 0.02F, depth);
            this.box("978d7b", s * (face - fill * 0.5F), (y0 + y1) * 0.5F, z, fill, y1 - y0 + 0.02F, depth);
         }
      }

      for (float x : new float[]{-12.650001F, 12.650001F}) {
         for (int dir : new int[]{-1, 1}) {
            for (int k = 1; k <= (x > 0.0F ? 3 : 5); k++) {
               this.segment(this.world, false, "cylinder", "c9c7bd", x, 37.5F, z + dir * 2.6F, x, 1.1F, z + dir * (6.0F + k * (x > 0.0F ? 12.0F : 7.5F)), 0.08F);
            }
         }
      }

      for (int s : new int[]{-1, 1}) {
         for (int dir : new int[]{-1, 1}) {
            this.put(this.world, false, "box", "ffe0a3", s * 7.0F, 16.45F, z + dir * 2.65F, 5.5F, 0.24F, 0.16F, 0.0F, 0.0F, true);
         }

         this.recordLampPool(s * 7.0F, 0.215F, z, 13.0F, false);
      }
   }

   private void suspensionSpan(JourneySimulation.Chunk c, float start, float end) {
      int lap = Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP);
      float len = (float)c.length;
      float from = lap == 7 ? 4.0F : (lap == 8 ? start - 4.0F : start);
      float to = lap == 7 ? len - 4.0F : (lap == 6 ? end + 4.0F : end);
      float step = (to - from) / Math.max(1, Math.round((to - from) / 6.0F));

      for (float x : new float[]{-12.650001F, -0.45F, 0.45F, 12.650001F}) {
         int cableIdx = 0;

         for (float z = from; z < to - 0.01F; z += step) {
            float y0 = this.cableY(lap, z, len);
            float y1 = this.cableY(lap, z + step, len);
            this.segment(this.world, false, "cylinder", "d8d6cc", x, y0, z, x, y1, z + step, Math.abs(x) > 1.0F ? 0.34F : 0.28F);
            if (Math.abs(x) > 1.0F && cableIdx % 2 == 1 && y1 > 3.2F) {
               this.put(this.world, false, "sphere", "ffe2a8", x, y1 + 0.12F, z + step, 0.42F, 0.42F, 0.42F, 0.0F, 0.0F, true);
            }

            if (y1 > 2.4F && z + step < to - 0.5F) {
               this.box("c9c7bd", x, (y1 + 0.9F) * 0.5F, z + step, 0.09F, y1 - 0.9F, 0.09F);
            }

            cableIdx++;
         }
      }

      if (lap == 7) {
         this.bridgeTower(4.0F);
         this.bridgeTower(len - 4.0F);
      }

      if (lap != 7) {
         for (int side : new int[]{-1, 1}) {
            this.box("978d7b", side * 13.0F, 0.9F, lap == 6 ? start + 2.5F : end - 2.5F, 1.7F, 2.6F, 5.0F);
         }
      }
   }

   private void archSpan(float mid, float len) {
      float half = len * 0.5F - 7.0F;
      float rise = 27.0F;
      int n = Math.max(6, Math.round(half * 2.0F / 5.0F));

      for (float x : new float[]{-0.5F, 0.5F}) {
         for (int k = 0; k < n; k++) {
            float t0 = -1.0F + 2.0F * k / n;
            float t1 = -1.0F + 2.0F * (k + 1) / n;
            float y0 = 1.2F + rise * (1.0F - t0 * t0);
            float y1 = 1.2F + rise * (1.0F - t1 * t1);
            this.segment(this.world, false, "box", "5b8191", x, y0, mid + t0 * half, x, y1, mid + t1 * half, 0.62F);
         }
      }

      for (int k = 1; k < n; k++) {
         float t = -1.0F + 2.0F * k / n;
         float y = 1.2F + rise * (1.0F - t * t);
         float z = mid + t * half;
         this.box("4c6f7e", 0.0F, y, z, 1.5F, 0.3F, 0.3F);
         if (y > 3.0F) {
            this.box("c9cdd0", 0.0F, (y + 1.0F) * 0.5F, z, 0.1F, y - 1.0F, 0.1F);
         }
      }

      for (int end : new int[]{-1, 1}) {
         this.box("9aa0a2", 0.0F, 0.9F, mid + end * half, 2.0F, 1.8F, 3.4F);
      }
   }

   private void riverCrossing(JourneySimulation.Chunk c, float start, float end, int district) {
      float mid = (start + end) * 0.5F;
      float len = end - start;
      this.surfaceBox("water", "4f7f8c", 0.0F, -15.0F, mid, 900.0F, 0.1F, len);
      this.box("6f7a72", 0.0F, -17.0F, mid, 900.0F, 1.0F, len);

      for (int bank = 0; bank < 2; bank++) {
         boolean land = bank == 0
            ? this.simulation.chunkAt(Math.max(0.0, c.start - 0.01)).terrain != JourneySimulation.Terrain.BRIDGE
            : this.simulation.chunkAt(c.end() + 0.01).terrain != JourneySimulation.Terrain.BRIDGE;
         if (land) {
            float z = bank == 0 ? start + 1.2F : end - 1.2F;
            this.box("978d7b", 0.0F, -8.0F, z, 900.0F, 16.0F, 2.4F);
            float quay = bank == 0 ? z + 3.0F : z - 3.0F;
            this.box("7d766a", 0.0F, -14.3F, quay, 900.0F, 1.6F, 4.0F);
            this.box("5d5749", 0.0F, -13.45F, quay, 900.0F, 0.12F, 4.2F);

            for (float x = -236.0F; x <= 120.0F; x += 12.0F) {
               if (Math.abs(x) > 13.3F) {
                  this.box("2a2c2e", x, -14.4F, bank == 0 ? quay + 2.05F : quay - 2.05F, 0.5F, 1.6F, 0.2F);
                  this.put(this.world, false, "cylinder", "3a3d40", x + 5.0F, -13.15F, quay, 0.4F, 0.5F, 0.4F, 0.0F, 0.0F, false);
               }
            }

            for (float y = -10.5F; y < -1.0F; y += 3.5F) {
               this.box("aba18d", 0.0F, y, bank == 0 ? z + 1.22F : z - 1.22F, 900.0F, 0.18F, 0.1F);
            }

            for (int side : new int[]{-1, 1}) {
               this.box("aba18d", side * 231.7F, 0.06F, z, 438.0F, 0.3F, 2.9F);
            }
         }
      }

      this.box("9fa39c", 0.0F, -0.42F, mid, 25.0F, 0.84F, len);
      this.box("5b6468", 0.0F, -1.15F, mid, 23.800001F, 0.7F, len);

      for (int side : new int[]{-1, 1}) {
         this.box("c9ccc6", side * 12.05F, 0.35F, mid, 0.4F, 0.7F, len);
         this.box("56636a", side * 12.05F, 1.25F, mid, 0.09F, 0.09F, len);
         this.box("56636a", side * 12.05F, 0.95F, mid, 0.06F, 0.06F, len);

         for (float z = (float)Math.ceil(start / 3.0F) * 3.0F; z < end; z += 3.0F) {
            this.box("56636a", side * 12.05F, 1.0F, z, 0.08F, 0.6F, 0.08F);
         }

         for (float z = (float)Math.ceil(start / 18.0F) * 18.0F + 9.0F; z < end; z += 18.0F) {
            this.box("56636a", side * 12.2F, 3.0F, z, 0.12F, 4.6F, 0.12F);
            this.put(this.world, false, "sphere", "f1d49b", side * 11.900001F, 5.2F, z, 0.7F, 0.2F, 0.36F, 0.0F, 0.0F, true);
            this.recordLampPool(side * 7.6F, 0.215F, z, 8.6F, false);
         }
      }

      if (district == 3) {
         this.archSpan(mid, len);

         for (float z = start + 11.0F; z < end; z += 22.0F) {
            for (float xx : new float[]{-7.5F, 0.0F, 7.5F}) {
               this.box("8d9189", xx, -8.4F, z, 1.6F, 14.8F, 1.6F);
               this.box("7d8179", xx, -14.2F, z, 2.6F, 1.8F, 2.6F);
            }

            this.box("8d9189", 0.0F, -1.0F, z, 23.6F, 0.5F, 2.2F);
         }
      } else {
         this.suspensionSpan(c, start, end);
         this.distantSkyline(c, start, end);
      }
   }

   private void elevatedLine(float z) {
      for (int edge : new int[]{-1, 1}) {
         this.box("2f4a40", 0.0F, 7.1499996F, z + edge * 3.1F, 420.0F, 1.1F, 0.3F);
         this.box("2f4a40", 0.0F, 7.73F, z + edge * 3.1F, 420.0F, 0.1F, 0.6F);
         this.box("2f4a40", 0.0F, 6.62F, z + edge * 3.1F, 420.0F, 0.1F, 0.6F);
         this.box("56615b", 0.0F, 8.8F, z + edge * 3.55F, 420.0F, 0.07F, 0.07F);
         this.box("56615b", 0.0F, 8.3F, z + edge * 3.55F, 420.0F, 0.05F, 0.05F);

         for (int rail : new int[]{-1, 1}) {
            this.box("9a9d9e", 0.0F, 8.12F, z + edge * 1.5F + rail * 0.72F, 420.0F, 0.1F, 0.08F);
         }
      }

      this.box("4a4338", 0.0F, 7.9199996F, z, 420.0F, 0.22F, 5.6F);
      float[] bents = new float[]{
         0.0F, -13.5F, 13.5F, -40.0F, 40.0F, -66.0F, 66.0F, -92.0F, 92.0F, -118.0F, 118.0F, -144.0F, 144.0F, -170.0F, 170.0F, -196.0F, 196.0F
      };

      for (float x : bents) {
         this.box("2f4a40", x, 6.1499996F, z, 0.6F, 0.9F, 7.0F);

         for (int edge : new int[]{-1, 1}) {
            this.box("2f4a40", x, 2.85F, z + edge * 2.9F, 0.46F, 5.7F, 0.46F);
            this.box("3c5a4e", x, 0.5F, z + edge * 2.9F, 0.8F, 1.0F, 0.8F);
            this.segment(this.world, false, "box", "2f4a40", x, 4.1F, z + edge * 2.9F, x, 5.7F, z + edge * 1.2F, 0.2F);
         }
      }

      for (float x = -204.0F; x <= 204.0F; x += 6.0F) {
         this.box("2f4a40", x, 7.1499996F, z, 0.14F, 0.9F, 6.2F);
      }
   }

   private void elevatedTrain(float night) {
      double time = this.simulation.time();
      boolean lit = night > 0.3F;

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(140.0, 300.0)) {
         if (c.terrain == JourneySimulation.Terrain.TUNNEL && this.simulation.interchange(c) == 0) {
            float z = (float)(c.start + 60.0 - this.origin);

            for (int track = 0; track < 2; track++) {
               int dir = track == 0 ? 1 : -1;
               double period = 36.0;
               double speed = 15.0;
               double t = (time + track * 18 + JourneySimulation.noise(c.seed + 3L) * period) % period;
               float head = (float)(t * speed - 215.0) * dir;
               float tz = z + dir * -1.5F;

               for (int k = 0; k < 6; k++) {
                  float x = head - dir * k * 16.3F;
                  if (!(Math.abs(x) > 202.0F)) {
                     this.cullCenter.set(x, 9.7F, tz);
                     if (this.seen(this.cullCenter, 9.0F)) {
                        this.put(this.moving, true, "box", "b9bfc4", x, 9.95F, tz, 15.7F, 2.9F, 2.7F, 0.0F, 0.0F, false);
                        this.put(this.moving, true, "box", lit ? "f3e3ac" : "27333b", x, 10.45F, tz, 14.5F, 0.8F, 2.76F, 0.0F, 0.0F, lit);
                        this.put(this.moving, true, "box", "8e959a", x, 11.46F, tz, 15.0F, 0.14F, 2.2F, 0.0F, 0.0F, false);
                        this.put(this.moving, true, "box", "4d5357", x, 8.36F, tz, 13.6F, 0.36F, 2.1F, 0.0F, 0.0F, false);
                        if (k == 0) {
                           this.put(this.moving, true, "sphere", "fff2c8", x + dir * 7.9F, 9.4F, tz, 0.2F, 0.3F, 1.2F, 0.0F, 0.0F, true);
                        }

                        if (k == 5) {
                           this.put(this.moving, true, "sphere", "d8342c", x - dir * 7.9F, 9.4F, tz, 0.2F, 0.3F, 1.2F, 0.0F, 0.0F, true);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void sidewalkWalkers(JourneySimulation.Chunk c, double time, float activity, float demand) {
      boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
      float junction = (float)(c.stopLine() + 10.0 - c.start);
      int d = this.district(c);
      float busy = activity * (0.4F + 0.4F * Math.min(1.5F, demand));

      for (int k = 0; k < (int)(c.length / 6.0); k++) {
         long id = c.seed * 59L + k * 227L;
         if (!(JourneySimulation.noise(id + 9L) > busy)) {
            int side = k % 2 == 0 ? -1 : 1;
            float beat = 5.0F + (float)JourneySimulation.noise(id + 5L) * 5.0F;
            float local = 12.0F + (float)JourneySimulation.noise(id + 1L) * ((float)c.length - 24.0F);
            if ((!town || !(Math.abs(local - junction) < beat + 11.0F))
               && !this.gapAt(c, local, beat + 5.0F, 0)
               && (side <= 0 || !this.forecourtAt(c.start + local, beat + 19.0F))
               && !this.nearBusStop(c, side, local, beat + 5.0F)
               && (side >= 0 || !(Math.abs(local - this.nightStandZ(c)) < beat + 3.0F))) {
               double pace = 1.15 + JourneySimulation.noise(id + 3L) * 0.5;
               double lap = 4.0F * beat / pace;
               double u = (time + JourneySimulation.noise(id + 2L) * lap) % lap / lap;
               boolean out = u < 0.5;
               boolean park = d == 2 && side > 0;
               this.humanX = side * (11.3F + (park ? 7.2F + (k % 3 - 1) * 0.6F : (side > 0 ? 4.2F + k % 2 * 0.7F : 3.55F)));
               this.humanZ = (float)(c.start + local - this.origin) + (float)((out ? u * 4.0 - 1.0 : 3.0 - u * 4.0) * beat);
               this.humanBase = park ? 0.08F : 0.27F;
               this.cullCenter.set(this.humanX, 1.0F, this.humanZ);
               if (this.seen(this.cullCenter, 2.3F)) {
                  boolean runner = park && k % 5 == 0;
                  this.aim(out ? 0.0F : 180.0F);
                  this.humanScale = 0.92F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.14F;
                  this.figure(
                     id, Math.floorMod(id, 61), runner ? 1.0F : (float)Math.min(1.0, pace / 1.3), (float)(time * pace * (runner ? 5.2 : 3.4) + id % 7L), 0
                  );
                  this.visiblePeople++;
                  this.chatter("chat", id, 23.0, 0.2);
               }
            }
         }
      }
   }

   private int drawnModel(int model, long id) {
      return model == 11 ? 0 : (model == 9 ? (Math.floorMod(id, 5) < 3 ? 0 : 2) : model);
   }

   private String drawnPaint(int model, String color) {
      return model == 11 ? (this.avenue ? "f4f5f3" : "1d2b52") : (model == 9 ? "f2c230" : ((model < 3 || model > 5) && model != 7 ? color : null));
   }

   private void policeLights(long id, float x, float z, float yaw, float night) {
      double a = Math.toRadians(yaw);
      float sin = (float)Math.sin(a);
      float cos = (float)Math.cos(a);
      double beat = (this.simulation.time() * 3.1 + id * 0.37) % 1.0;
      boolean red = beat < 0.5;
      boolean flash = beat % 0.5 < 0.34;
      float bx = x - sin * 0.38F;
      float bz = z - cos * 0.38F;
      float y = this.vehicles.roof(0) + 0.13F + 0.1F;
      this.put(this.moving, true, "box", "1b1d20", bx, y - 0.06F, bz, 1.3F, 0.08F, 0.3F, yaw, 0.0F, false);

      for (int side : new int[]{-1, 1}) {
         boolean lit = flash && side < 0 == red;
         String c = side < 0 ? (lit ? "ff2a24" : "5a1512") : (lit ? "2b6bff" : "132a5e");
         float lx = bx + cos * side * 0.36F;
         float lz = bz - sin * side * 0.36F;
         this.put(this.moving, true, "box", c, lx, y + 0.06F, lz, 0.56F, 0.17F, 0.3F, yaw, 0.0F, lit);
         if (lit) {
            this.put(
               this.moving,
               true,
               "sphere",
               c,
               lx,
               y + 0.12F,
               lz,
               night > 0.3F ? 1.5F : 0.9F,
               night > 0.3F ? 0.6F : 0.4F,
               night > 0.3F ? 1.1F : 0.6F,
               yaw,
               0.0F,
               true
            );
         }

         boolean strobe = flash && side < 0 != red;
         this.put(
            this.moving,
            true,
            "box",
            strobe ? "f4f8ff" : "8a9096",
            x + sin * 2.47F + cos * side * 0.34F,
            0.99F,
            z + cos * 2.47F - sin * side * 0.34F,
            0.2F,
            0.09F,
            0.08F,
            yaw,
            0.0F,
            strobe
         );
      }

      if (this.avenue) {
         for (int side : new int[]{-1, 1}) {
            this.put(
               this.moving,
               true,
               "box",
               "1f4fa3",
               x + cos * side * 1.348F - sin * 0.1F,
               1.02F,
               z - sin * side * 1.348F - cos * 0.1F,
               0.03F,
               0.2F,
               3.2F,
               yaw,
               0.0F,
               false
            );
         }
      }
   }

   private void cabLight(long id, int body, float x, float z, float yaw, float lift) {
      double a = Math.toRadians(yaw);
      boolean free = JourneySimulation.noise(id * 13L + 5L) < 0.6;
      this.put(
         this.moving,
         true,
         "box",
         free ? "ffe9a8" : "b9ad8c",
         x - (float)Math.sin(a) * (body == 0 ? 0.42F : 0.5F),
         this.vehicles.roof(body) + lift + 0.08F,
         z - (float)Math.cos(a) * (body == 0 ? 0.42F : 0.5F),
         0.46F,
         0.14F,
         0.2F,
         yaw,
         0.0F,
         free
      );
   }

   private void craftAt(float x, float y, float z, float heading) {
      this.craftAt(x, y, z, heading, 0.0F);
   }

   private void craftAt(float x, float y, float z, float heading, float pitch) {
      this.craftPitch = pitch;
      double p = Math.toRadians(pitch);
      this.craftPitchCos = (float)Math.cos(p);
      this.craftPitchSin = (float)Math.sin(p);
      this.craftX = x;
      this.craftY = y;
      this.craftZ = z;
      this.craftYaw = heading;
      double a = Math.toRadians(heading);
      this.craftCos = (float)Math.cos(a);
      this.craftSin = (float)Math.sin(a);
   }

   private ModelInstance part(
      String shape, String color, float fore, float up, float side, float length, float height, float beam, float turn, float roll, boolean emit
   ) {
      float f = fore * this.craftPitchCos - up * this.craftPitchSin;
      float u = fore * this.craftPitchSin + up * this.craftPitchCos;
      return this.put(
         this.craftStatic ? this.world : this.moving,
         !this.craftStatic,
         shape,
         color,
         this.craftX + f * this.craftCos + side * this.craftSin,
         this.craftY + u,
         this.craftZ - f * this.craftSin + side * this.craftCos,
         length,
         height,
         beam,
         this.craftYaw + turn,
         roll + this.craftPitch,
         emit
      );
   }

   private void part(String color, float fore, float up, float side, float length, float height, float beam) {
      this.part("box", color, fore, up, side, length, height, beam, 0.0F, 0.0F, false);
   }

   private void bow(String color, float fore, float up, float height, float beam) {
      this.part("box", color, fore, up, 0.0F, beam * 0.7071F, height, beam * 0.7071F, 45.0F, 0.0F, false);
   }

   private void wake(float stern, float length, float beam) {
      float travelled = this.craftX * this.craftCos - this.craftZ * this.craftSin;
      float step = Math.max(1.1F, beam * 0.5F);
      float slide = (travelled % step + step) % step;
      long first = (long)Math.floor(travelled / step);
      float run = length * 1.6F;
      int trail = Math.max(4, Math.min(26, (int)(run / step)));

      for (int k = 0; k < trail; k++) {
         float back = k * step + slide;
         float u = back / (trail * step);
         long patch = first - k;
         float wander = (float)(JourneySimulation.noise(patch * 13L + 5L) - 0.5) * beam * 0.34F;
         float size = 0.8F + (float)JourneySimulation.noise(patch * 7L + 3L) * 0.6F;
         float fade = (float)Math.pow(1.0F - u, 1.5);
         this.foam(stern - back, wander, 0.0F, step * 2.8F * size, beam * (1.1F + 0.7F * u) * size, fade * 0.85F);
         this.foam(stern - back, wander * 0.5F, 0.0F, step * 1.9F, beam * 0.55F, fade * fade);
      }

      float bow = -stern;
      float reach = Math.min(-2.0F * stern + length * 1.2F, length * 4.0F);
      int arms = Math.max(5, Math.min(18, (int)(reach / (step * 1.4F))));
      float armStep = reach / arms;
      float armSlide = (travelled % armStep + armStep) % armStep;

      for (int k = 0; k < arms; k++) {
         float back = k * armStep + armSlide;
         float u = back / reach;
         float spread = beam * 0.5F + back * 0.36F;

         for (int side = -1; side <= 1; side += 2) {
            this.foam(bow - back, side * spread, side * -19.5F, armStep * 2.4F, beam * 0.3F + 0.7F + back * 0.05F, (1.0F - u) * 0.9F);
         }
      }

      this.foam(bow * 0.94F, 0.0F, 0.0F, beam * 0.9F, beam * 1.5F, 0.95F);
   }

   private void foam(float fore, float side, float turn, float length, float width, float strength) {
      double a = Math.toRadians(this.craftYaw + turn);
      this.overlays
         .foam(
            this.craftX + fore * this.craftCos + side * this.craftSin,
            this.craftY + 0.07F,
            this.craftZ - fore * this.craftSin + side * this.craftCos,
            (float)Math.cos(a),
            (float)(-Math.sin(a)),
            length,
            width,
            strength
         );
   }

   private void runningLights(float fore, float up, float beam, float night) {
      if (!(night < 0.3F)) {
         this.part("sphere", "fff2c8", fore, up, 0.0F, 0.4F, 0.4F, 0.4F, 0.0F, 0.0F, true);
         this.part("sphere", "ff3b30", fore - 1.0F, up - 2.2F, -beam * 0.5F, 0.3F, 0.3F, 0.3F, 0.0F, 0.0F, true);
         this.part("sphere", "3ddc6a", fore - 1.0F, up - 2.2F, beam * 0.5F, 0.3F, 0.3F, 0.3F, 0.0F, 0.0F, true);
      }
   }

   private static String pick(String[] from, long seed) {
      return from[Math.min(from.length - 1, (int)(JourneySimulation.noise(seed) * from.length))];
   }

   private CraftModels.Craft craft(String name, long slot, float night) {
      CraftModels.Craft c = this.craftModels.pose(name, slot, this.craftX, this.craftY, this.craftZ, this.craftYaw, this.craftPitch);
      boolean lit = night > 0.3F;
      return c.glow("window", lit ? 0.95F : 0.0F, lit ? 0.86F : 0.0F, lit ? 0.62F : 0.0F)
         .glow("mast", lit ? 1.0F : 0.08F, lit ? 0.95F : 0.08F, lit ? 0.8F : 0.06F)
         .glow("navL", lit ? 1.0F : 0.1F, lit ? 0.15F : 0.0F, lit ? 0.12F : 0.0F)
         .glow("navR", lit ? 0.15F : 0.0F, lit ? 1.0F : 0.1F, lit ? 0.35F : 0.0F);
   }

   private void containers(CraftModels.Craft c, long seed) {
      int turn = (int)(JourneySimulation.noise(seed + 21L) * BOXES.length);

      for (int k = 0; k < BOX_NAMES.length; k++) {
         c.paint(BOX_NAMES[k], BOXES[(turn + k * 3) % BOXES.length]);
      }
   }

   private void tug(long slot, long livery, float night) {
      this.craft("tug", slot, night)
         .paint("hull", pick(HULLS, livery + 3L))
         .paint("band", pick(BANDS, livery + 4L))
         .paint("house", JourneySimulation.noise(livery + 6L) < 0.5 ? "e8e6de" : "dcc9a0");
   }

   private void barge(long seed) {
      boolean sand = JourneySimulation.noise(seed + 3L) < 0.4;
      CraftModels.Craft b = this.craft("barge", seed, 0.0F)
         .paint("hull", pick(HULLS, seed + 5L))
         .show("sand", sand)
         .show("boxes", !sand)
         .show("boxes2", !sand && JourneySimulation.noise(seed + 9L) < 0.6);
      this.containers(b, seed);
   }

   private void ferry(long seed, float night) {
      this.craft("ferry", seed, night)
         .paint("hull", "e9ebe8")
         .paint("boot", "2b3a4a")
         .paint("deck", "b9b3a2")
         .paint("band", JourneySimulation.noise(seed + 5L) < 0.5 ? "1f4f8f" : "e57b25");
   }

   private CraftModels.Craft coaster(long seed, float night) {
      return this.craft("coaster", seed, night)
         .paint("hull", pick(HULLS, seed + 3L))
         .paint("boot", pick(BOOTS, seed + 7L))
         .paint("band", pick(BANDS, seed + 4L))
         .paint("deck", JourneySimulation.noise(seed + 8L) < 0.5 ? "6b4a3a" : "3f6b52")
         .spin("radar", (float)(this.simulation.time() * 40.0 % 360.0));
   }

   private void speedboat(long seed) {
      this.craft("speedboat", seed, 0.0F)
         .paint("hull", "eef0ee")
         .paint("boot", "2b3a4a")
         .paint("deck", "d9d2c0")
         .paint("band", JourneySimulation.noise(seed + 2L) < 0.5 ? "b3302a" : "1f4f8f")
         .paint("shirt", SHIRTS[(int)(JourneySimulation.noise(seed + 1L) * SHIRTS.length)]);
   }

   private void canoe(long seed) {
      this.craft("canoe", seed, 0.0F)
         .paint("hull", "6b4a2f")
         .paint("boot", "5a3d26")
         .paint("deck", "7a5636")
         .paint("shirt", SHIRTS[(int)(JourneySimulation.noise(seed + 1L) * SHIRTS.length)])
         .paint("box1", pick(BOXES, seed + 4L))
         .show("cargo", JourneySimulation.noise(seed + 2L) < 0.6);
   }

   private void lagoonFerry(long seed, float night) {
      this.craft("waterbus", seed, night)
         .paint("hull", "eef0ee")
         .paint("boot", "2b3a4a")
         .paint("deck", "c9c2ae")
         .paint("band", JourneySimulation.noise(seed + 5L) < 0.5 ? "1f4f8f" : "2f7d58")
         .paint("shirt", SHIRTS[(int)(JourneySimulation.noise(seed + 1L) * SHIRTS.length)]);
   }

   private void shipping(float night) {
      double time = this.simulation.time();

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(520.0, 560.0)) {
         if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
            int lap = Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP);
            float len = (float)c.length;
            float base = (float)(c.start - this.origin);
            if (this.avenue) {
               if (!(Math.abs(c.start + len * 0.5 - this.simulation.position()) > 330.0)) {
                  float water = -14.95F;
                  float[] lanes = lap == 12
                     ? new float[]{22 * Math.round(len * 0.3F / 22.0F), 22 * Math.round(len * 0.7F / 22.0F)}
                     : (
                        lap == 6
                           ? new float[]{len * 0.5F, len * 0.8F, len * 0.65F}
                           : (
                              lap == 8
                                 ? new float[]{(len - 100.0F) * 0.2F, (len - 100.0F) * 0.6F, (len - 100.0F) * 0.4F}
                                 : new float[]{len * 0.3F, len * 0.68F, len * 0.5F}
                           )
                     );

                  for (int n = 0; n < lanes.length; n++) {
                     boolean quick = n == 2;
                     if (!quick || lap != 7) {
                        int dir = n == 1 ? -1 : 1;
                        double speed = quick ? 13.0 : 4.2 + JourneySimulation.noise(c.seed + n * 7) * 2.2;
                        double span = 580.0;

                        for (int k = 0; k < 3; k++) {
                           double run = time * speed + (JourneySimulation.noise(c.seed + n * 11) + k / 3.0) * span;
                           long trip = (long)Math.floor(run / span);
                           float along = (float)(run % span);
                           float x = dir > 0 ? -250.0F + along : 330.0F - along;
                           long seed = c.seed * 3L + n * 5 + k * 29 + trip * 17L;
                           double type = JourneySimulation.noise(seed);
                           this.cullCenter.set(x, water + 3.0F, base + lanes[n]);
                           if (this.seen(this.cullCenter, quick ? 12.0F : 44.0F)) {
                              this.craftAt(x, water, base + lanes[n], dir > 0 ? 0.0F : 180.0F);
                              if (quick) {
                                 this.speedboat(seed);
                                 this.wake(-3.2F, 15.0F, 2.4F);
                              } else if (type < 0.3) {
                                 this.coaster(seed, night).model.transform.scale(0.75F, 0.75F, 0.75F);
                                 this.wake(-20.25F, 19.5F, 7.5F);
                              } else if (type < 0.6) {
                                 this.tug(seed, seed, night);
                                 this.wake(-4.5F, 9.0F, 3.6F);
                                 this.craftAt(x + dir * 20.6F, water, base + lanes[n], dir > 0 ? 0.0F : 180.0F);
                                 this.barge(seed);
                              } else {
                                 this.ferry(seed, night);
                                 this.wake(-13.0F, 16.0F, 7.5F);
                              }
                           }
                        }
                     }
                  }
               }
            } else if (lap == 6) {
               double total = len;
               JourneySimulation.Chunk next = c;

               for (int kx = 0; kx < 2; kx++) {
                  next = this.simulation.chunkAt(next.end() + 0.01);
                  if (next.terrain == JourneySimulation.Terrain.BRIDGE) {
                     total += next.length;
                  }
               }

               float water = -2.1F;
               float[] lanes = new float[]{-24.0F, -40.0F, -56.0F, 19.0F};

               for (int nx = 0; nx < lanes.length; nx++) {
                  int dir = nx % 2 == 0 ? 1 : -1;
                  boolean motor = nx == 1 || nx == 2;
                  double speed = nx == 2 ? 11.0 : (motor ? 5.5 : 1.6);
                  double span = total - (nx == 3 ? 50 : 100);

                  for (int kxx = 0; kxx < (motor ? 2 : 3); kxx++) {
                     double run = time * speed + (kxx + JourneySimulation.noise(c.seed + nx * 13 + kxx) * 0.6) * span / (motor ? 2 : 3);
                     long trip = (long)Math.floor(run / span);
                     float along = (float)(run % span);
                     float z = base + (nx == 3 ? 25 : 75) + (dir > 0 ? along : (float)span - along);
                     long seed = c.seed * 5L + nx * 7 + kxx * 3 + trip * 19L;
                     this.cullCenter.set(lanes[nx], 0.0F, z);
                     if (this.seen(this.cullCenter, 14.0F)) {
                        this.craftAt(lanes[nx], water, z, dir > 0 ? -90.0F : 90.0F);
                        if (nx == 2) {
                           this.speedboat(seed);
                           this.wake(-3.2F, 13.0F, 2.4F);
                        } else if (motor) {
                           this.lagoonFerry(seed, night);
                           this.wake(-6.0F, 8.0F, 2.9F);
                        } else {
                           this.canoe(seed);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void helicopter(float x, float y, float z, float heading, long id, String body, String trim, float night) {
      this.craftAt(x, y, z, heading);
      double time = this.simulation.time();
      boolean beat = time * 1.6 % 1.0 < 0.25;
      this.craft("helicopter", id, night)
         .paint("hull", body)
         .paint("band", trim)
         .spin("rotor", (float)(time * 830.0 % 360.0))
         .spin("tailrotor", (float)(time * 1400.0 % 360.0))
         .glow("beacon", night > 0.3F ? 1.0F : 0.08F, night > 0.3F ? 0.15F : 0.0F, 0.0F)
         .glow("strobe", beat && night > 0.3F ? 1.0F : 0.05F, beat && night > 0.3F ? 1.0F : 0.05F, beat && night > 0.3F ? 1.0F : 0.05F);
   }

   private void seaplane(float x, float y, float z, float heading, float night) {
      this.craftAt(x, y, z, heading);
      double time = this.simulation.time();
      boolean flash = time * 1.1 % 1.0 < 0.12;
      this.craft("seaplane", 7L, night)
         .paint("hull", "eef0ee")
         .paint("wing", "e3b53c")
         .paint("band", "b3302a")
         .paint("belly", "d9dcd8")
         .spin("prop", (float)(time * 900.0 % 360.0))
         .glow("strobe", flash ? 1.0F : 0.05F, flash ? 1.0F : 0.05F, flash ? 1.0F : 0.05F)
         .glow("lamp", 0.1F, 0.1F, 0.08F);
   }

   private float escortHeight(double worldZ) {
      double near = 1.0E9;

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(400.0, 700.0)) {
         if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
            near = Math.min(near, worldZ < c.start ? c.start - worldZ : (worldZ > c.end() ? worldZ - c.end() : 0.0));
         }
      }

      float t = MathUtils.clamp((float)(near - 25.0) / 95.0F, 0.0F, 1.0F);
      t = t * t * (3.0F - 2.0F * t);
      return 62.0F - 43.5F * t;
   }

   private void aircraft(float night) {
      double time = this.simulation.time();
      float hero = (float)(this.simulation.position() - this.origin);
      double pass = (time + this.simulation.profile().seed % 97L) % 104.0;
      if (pass < 9.0 && night < 0.6F) {
         float u = (float)(pass / 9.0);
         long trip = (long)Math.floor((time + this.simulation.profile().seed % 97L) / 104.0);
         this.craftAt(this.rx(this.simulation.lateral()) + 195.0F - u * 330.0F, 36.0F, hero + 100.0F - u * 150.0F, 155.6F);
         this.airliner(JETS[Math.floorMod(trip * 3L + 1L, JETS.length)], 50L, trip * 7L + this.simulation.profile().seed, false, false, night, time);
      }

      for (TrafficSimulation.Vehicle car : this.simulation.traffic()) {
         if (car.police() && car.kind == 0 && Math.floorMod(car.id, 8) == 0) {
            float z = (float)(car.z - this.origin) + 16.0F;
            float y = this.escortHeight(car.z + 16.0) + (float)Math.sin(time * 0.9 + car.id) * 0.5F;
            float x = this.rx(car.lateral()) - 0.6F;
            if (!(y > 40.0F)) {
               this.cullCenter.set(x, y, z);
               if (this.seen(this.cullCenter, 8.0F)) {
                  this.helicopter(x, y, z, 90.0F, car.id, this.avenue ? "f4f5f3" : "1d2b52", this.avenue ? "1f4fa3" : "e8e6de", night);
               }
            }
         }
      }

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(400.0, 500.0)) {
         if (c.terrain == JourneySimulation.Terrain.BRIDGE && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 7) {
            boolean circuit = Math.floorMod(c.id / JourneySimulation.EXPRESSWAY_LAP, 3) == 1;
            float mid = (float)(c.start + c.length * 0.5 - this.origin);
            double turn = time * 0.2 + JourneySimulation.noise(c.seed + 5L) * 6.28;
            float x = -84.0F + (float)Math.cos(turn) * 34.0F;
            float z = mid + (float)Math.sin(turn) * 60.0F;
            float y = (this.avenue ? 7 : 13) + (float)Math.sin(time * 0.7) * 0.6F;
            this.cullCenter.set(x, y, z);
            if (circuit && this.seen(this.cullCenter, 8.0F)) {
               this.helicopter(x, y, z, (float)Math.toDegrees(Math.atan2(-60.0 * Math.cos(turn), -34.0 * Math.sin(turn))), c.id, "b3302a", "eef0ee", night);
            }

            if (this.avenue) {
               double run = (time + JourneySimulation.noise(c.seed + 9L) * 84.0) % 84.0;
               if (run < 38.0) {
                  float lane = (float)(c.start - this.origin) + (float)c.length * 0.5F;
                  float go = (float)Math.max(0.0, run - 15.0);
                  float sx = run < 15.0 ? 75.0F - (float)run * 7.0F : -30.0F - 7.0F * go - 0.75F * go * go;
                  float sy = -13.0F + (go > 8.0F ? (go - 8.0F) * 2.4F : 0.0F);
                  this.cullCenter.set(sx, sy, lane);
                  if (sx > -250.0F && this.seen(this.cullCenter, 9.0F)) {
                     this.seaplane(sx, sy, lane, 180.0F, night);
                     if (go <= 8.0F) {
                        this.craftAt(sx, -14.95F, lane, 180.0F);
                        this.wake(-2.0F, 5.0F + go, 3.0F);
                     }
                  }
               }
            }
         }
      }
   }

   private boolean airfield(JourneySimulation.Chunk c) {
      return this.expressway && c.terrain == JourneySimulation.Terrain.COUNTRY && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 5;
   }

   private float waterLevel() {
      return this.avenue ? -15.0F : -2.2F;
   }

   private float quayTop() {
      return this.avenue ? -11.8F : -0.5F;
   }

   private static long visit(JourneySimulation.Chunk c) {
      return Math.floorDiv((long)c.id, (long)JourneySimulation.EXPRESSWAY_LAP);
   }

   private String jetModel(JourneySimulation.Chunk c, int k) {
      return JETS[Math.floorMod(visit(c) * 2L + k * 3 + this.simulation.profile().seed, JETS.length)];
   }

   private String shipModel(JourneySimulation.Chunk c) {
      return SHIPS[Math.floorMod(visit(c) * 5L + this.simulation.profile().seed, SHIPS.length)];
   }

   private void airliner(String model, long slot, long livery, boolean gear, boolean lamps, float night, double time) {
      String band = LIVERY[Math.floorMod(livery, LIVERY.length)];
      String hull = pick(new String[]{"eef0ee", "eef0ee", "f1ead6", "d5d9dc"}, livery + 1L);
      boolean flash = time * 1.1 % 1.0 < 0.12;
      boolean beat = time * 0.9 % 1.0 < 0.18;
      CraftModels.Craft a = this.craft(model, slot, night)
         .paint("hull", hull)
         .paint("band", band)
         .paint("cowl", JourneySimulation.noise(livery + 2L) < 0.4 ? band : hull)
         .paint("belly", JourneySimulation.noise(livery + 3L) < 0.25 ? band : "9aa3a8")
         .show("gear", gear)
         .glow("strobe", flash ? 1.0F : 0.05F, flash ? 1.0F : 0.05F, flash ? 1.0F : 0.05F)
         .glow("beacon", beat ? 1.0F : 0.08F, beat ? 0.15F : 0.0F, 0.0F)
         .glow("lamp", lamps ? 1.0F : 0.1F, lamps ? 0.96F : 0.1F, lamps ? 0.85F : 0.08F);
      if (a.has("prop")) {
         a.spin("prop", (float)(time * 900.0 % 360.0));
      }
   }

   private void airfieldScenery(JourneySimulation.Chunk c, float start, float end) {
      float len = end - start;
      float mid = (start + end) * 0.5F;
      float from = 6.0F;
      float to = end + 55.0F;
      float run = to - from;
      float runMid = (from + to) * 0.5F;
      float lead = start - 62.0F;
      float fenceMid = (lead + end) * 0.5F;
      float fenceLen = end - lead;
      this.surfaceBox("grass", this.avenue ? "5f7f4a" : "7f9450", -79.0F, -0.03F, fenceMid, 124.0F, 0.1F, fenceLen);

      for (float z = lead + 3.0F; z < end; z += 6.0F) {
         this.box("8a9096", -18.5F, 1.1F, z, 0.08F, 2.2F, 0.08F);
      }

      this.box("9aa0a2", -18.5F, 2.15F, fenceMid, 0.05F, 0.05F, fenceLen);
      this.box("9aa0a2", -18.5F, 1.2F, fenceMid, 0.04F, 0.04F, fenceLen);
      this.box("9aa0a2", -18.5F, 0.3F, fenceMid, 0.04F, 0.04F, fenceLen);
      this.surfaceBox("asphalt", "4a4c50", -33.0F, 0.03F, start - 31.0F - 2.0F, 22.0F, 0.1F, 48.0F);

      for (int k = 0; k < 14; k++) {
         for (int row = 0; row < 2; row++) {
            long s = c.seed * 13L + k * 7 + row * 3;
            if (!(JourneySimulation.noise(s) < 0.3)) {
               String[] tone = new String[]{"d9dcd8", "2b2e33", "8a1f24", "2f5d8a", "9aa0a2", "c9b98a"};
               float px = -27.5F - row * 11;
               float pz = start - 10.0F - k * 3.1F;
               this.box(tone[(int)(JourneySimulation.noise(s + 1L) * tone.length)], px, 0.75F, pz, 4.3F, 0.9F, 1.8F);
               this.box("25323c", px - 0.2F, 1.45F, pz, 2.3F, 0.6F, 1.6F);
            }
         }
      }

      if (this.avenue) {
         this.box("9fa39c", -64.0F, -0.48F, end + 27.5F, 38.0F, 0.9F, 55.0F);

         for (float z = end + 8.0F; z < to; z += 11.5F) {
            for (float x = -78.0F; x <= -49.9F; x += 14.0F) {
               this.box("8d9189", x, -8.0F, z, 1.3F, 14.1F, 1.3F);
            }
         }
      } else {
         this.box("b8ad8c", -64.0F, -1.5F, end + 27.5F, 44.0F, 3.0F, 55.0F);
      }

      this.surfaceBox("asphalt", "34363a", -64.0F, 0.03F, runMid, 34.0F, 0.1F, run);
      this.surfaceBox("asphalt", "34363a", -52.0F, 0.03F, 21.0F, 58.0F, 0.1F, 30.0F);
      this.surfaceBox("asphalt", "45474b", -30.0F, 0.03F, (20.0F + end - 4.0F) * 0.5F, 13.0F, 0.1F, end - 4.0F - 20.0F);
      this.surfaceBox("asphalt", "45474b", -41.5F, 0.03F, end - 24.0F, 12.0F, 0.1F, 13.0F);
      this.box("e0b63a", -30.0F, 0.09F, (30.0F + end - 4.0F) * 0.5F, 0.26F, 0.02F, end - 4.0F - 30.0F);

      for (int s = -1; s <= 1; s += 2) {
         this.box("dedcc4", -64.0F + s * 16.2F, 0.09F, runMid, 0.3F, 0.02F, run);
      }

      for (float z = 46.0F; z < to - 6.0F; z += 13.0F) {
         this.box("dedcc4", -64.0F, 0.09F, z, 0.5F, 0.02F, 6.5F);
      }

      for (int k = 0; k < 8; k++) {
         this.box("dedcc4", -77.3F + k * 3.8F, 0.09F, 35.0F, 1.7F, 0.02F, 8.0F);
      }

      for (float z = from + 4.0F; z < to; z += 14.0F) {
         for (int s = -1; s <= 1; s += 2) {
            this.put(this.world, false, "sphere", "f6f2d8", -64.0F + s * 17.7F, 0.28F, z, 0.32F, 0.32F, 0.32F, 0.0F, 0.0F, true);
         }
      }

      for (float z = 30.0F; z < end - 6.0F; z += 14.0F) {
         for (int s = -1; s <= 1; s += 2) {
            this.put(this.world, false, "sphere", "3d7bff", -30.0F + s * 7, 0.24F, z, 0.26F, 0.26F, 0.26F, 0.0F, 0.0F, true);
         }
      }

      for (int k = -3; k <= 3; k++) {
         this.put(this.world, false, "sphere", "ff3b30", -64.0F + k * 4.6F, 0.3F, to - 1.0F, 0.34F, 0.34F, 0.34F, 0.0F, 0.0F, true);
      }

      for (int k = 0; k < 8; k++) {
         this.box("dedcc4", -77.3F + k * 3.8F, 0.09F, to - 22.0F, 1.7F, 0.02F, 8.0F);
      }

      for (int k = 0; k < 3; k++) {
         for (int sd = -1; sd <= 1; sd += 2) {
            this.put(this.world, false, "box", "e0b63a", -64.0F + sd * 4.4F, 0.09F, to - 4.5F - k * 3.8F, 10.5F, 0.02F, 0.8F, sd * 36, 0.0F, false);
         }
      }

      for (int k = 1; k <= 6; k++) {
         float z = to + k * 7;
         float low = this.waterLevel();
         boolean bar = k % 3 == 0;
         this.box("8a9096", -64.0F, (low + 1.6F) * 0.5F, z, 0.3F, 1.6F - low, 0.3F);
         this.box("8a9096", -64.0F, 1.6F, z, bar ? 13.0F : 5.0F, 0.14F, 0.14F);

         for (int j = bar ? -3 : -1; j <= (bar ? 3 : 1); j++) {
            this.put(this.world, false, "sphere", "fff6d8", -64.0F + j * 2, 1.84F, z, 0.38F, 0.38F, 0.38F, 0.0F, 0.0F, true);
         }
      }

      this.box("d9dcd8", -42.5F, 2.6F, len * 0.62F, 0.1F, 5.2F, 0.1F);
      this.box("e57b25", -42.5F, 5.0F, len * 0.62F + 1.0F, 0.5F, 0.5F, 2.0F);

      for (int k = 0; k < 3; k++) {
         for (int sd = -1; sd <= 1; sd += 2) {
            this.box("dedcc4", -64.0F + sd * 6, 0.09F, 56.0F + k * 13, 1.6F, 0.02F, 7.0F);
         }
      }

      for (int sd = -1; sd <= 1; sd += 2) {
         this.box("dedcc4", -64.0F + sd * 7.5F, 0.09F, 100.0F, 2.8F, 0.02F, 10.0F);
      }

      for (int k = 0; k < 4; k++) {
         this.put(this.world, false, "sphere", k < 2 ? "ff3b30" : "fff6d8", -83.5F - k * 1.2F, 0.5F, 68.0F, 0.5F, 0.5F, 0.5F, 0.0F, 0.0F, true);
      }

      this.box("e0b63a", -30.0F, 0.09F, 33.0F, 12.6F, 0.02F, 0.22F);

      for (int k = -4; k <= 4; k++) {
         this.box("e0b63a", -30.0F + k * 1.4F, 0.09F, 33.6F, 0.8F, 0.02F, 0.2F);
      }

      float hall = Math.min(len - 36.0F, 104.0F);
      float hz = len * 0.5F + 4.0F;
      this.surfaceBox("asphalt", "45474b", -96.0F, 0.03F, hz, 26.0F, 0.1F, hall + 16.0F);

      for (int k = 0; k <= 3; k++) {
         float mz = hz - hall * 0.5F + 2.0F + k * (hall - 4.0F) / 3.0F;
         this.box("8a9096", -108.4F, 9.5F, mz, 0.3F, 19.0F, 0.3F);
         this.box("2b2e33", -108.2F, 19.3F, mz, 0.5F, 1.3F, 3.4F);

         for (int i = -1; i <= 1; i++) {
            this.put(this.world, false, "sphere", "fff6d8", -107.9F, 19.3F, mz + i * 1.05F, 0.3F, 0.7F, 0.7F, 0.0F, 0.0F, true);
         }
      }

      MeshBuilder g = this.lm(-119.0F, hz);
      this.lmWall(g, "concrete", -110.0F, 0.0F, hz + hall * 0.5F, 0.0F, -1.0F, hall, 1.2F, 8.0F, 1.2F);
      this.lmWall(g, "glass_blue", -110.0F, 1.2F, hz + hall * 0.5F, 0.0F, -1.0F, hall, 6.0F, 4.0F, 3.0F);
      this.lmWall(g, "cladding", -110.0F, 7.2F, hz + hall * 0.5F, 0.0F, -1.0F, hall, 1.4F, 8.0F, 1.4F);
      this.lmWall(g, "stone", -110.0F, 0.0F, hz - hall * 0.5F, -1.0F, 0.0F, 18.0F, 8.6F, 6.0F, 4.3F);
      this.lmWall(g, "stone", -128.0F, 0.0F, hz + hall * 0.5F, 1.0F, 0.0F, 18.0F, 8.6F, 6.0F, 4.3F);
      this.lmFlat(g, "roof_white", -119.0F, hz, 18.0F, hall, 8.6F, 3, 10);
      this.lmBox(g, "cladding", -109.7F, 8.75F, hz, 0.9F, 0.5F, hall + 1.2F);
      this.lmBlock(g, "glass_green", -119.0F, hz, 7.0F, hall - 14.0F, 8.6F, 10.6F, 3.5F, 2.0F, 7);
      this.lmFlat(g, "roof_white", -119.0F, hz, 7.8F, hall - 13.2F, 10.6F, 2, 8);

      for (int k = 0; k < 6; k++) {
         this.lmBox(g, "cladding", k % 2 == 0 ? -113.2F : -124.6F, 9.3F, hz - hall * 0.4F + k * hall * 0.16F, 3.0F, 1.4F, 2.4F);
      }

      this.lmBox(g, "cladding", -110.2F, 12.2F, hz, 0.4F, 6.6F, 12.6F);
      this.lmQuad(g, "airport", -109.95F, 9.2F, hz + 6.0F, 0.0F, -1.0F, 12.0F, 6.0F);
      this.lmQuad(g, "arrivals", -112.0F, 4.6F, hz - hall * 0.5F - 0.07F, -1.0F, 0.0F, 7.0F, 3.5F);
      this.lmQuad(g, "departures", -126.0F, 4.6F, hz + hall * 0.5F + 0.07F, 1.0F, 0.0F, 7.0F, 3.5F);

      for (int k = 0; k < 2; k++) {
         float gz = hz + (k == 0 ? -1 : 1) * Math.min(26.0F, hall * 0.27F);
         float bz = gz + 4.2F;
         this.lmQuad(g, k == 0 ? "gate_1" : "gate_2", -109.93F, 5.5F, bz + 3.6F, 0.0F, -1.0F, 1.7F, 1.7F);
         this.put(this.world, false, "cylinder", "c9ccc6", -108.5F, 3.9F, bz, 3.3F, 2.9F, 3.3F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "8a9096", -108.5F, 1.25F, bz, 0.9F, 2.5F, 0.9F, 0.0F, 0.0F, false);
         this.box("d9dcd8", -104.7F, 3.9F, bz, 5.0F, 2.3F, 2.2F);
         this.box("c9ccc6", -101.2F, 3.85F, bz, 2.6F, 2.0F, 1.9F);
         this.box("b9bfc4", -100.0F, 3.85F, bz, 1.0F, 2.5F, 2.7F);

         for (int sd = -1; sd <= 1; sd += 2) {
            this.put(this.world, false, "glass", "6f8fa3", -104.7F, 4.25F, bz + sd * 1.12F, 4.6F, 0.7F, 0.05F, 0.0F, 0.0F, false);
         }

         this.box("8a9096", -101.6F, 1.45F, bz, 0.4F, 2.7F, 0.4F);
         this.box("3a3d40", -101.6F, 0.36F, bz, 0.8F, 0.5F, 2.5F);

         for (int sd = -1; sd <= 1; sd += 2) {
            this.put(this.world, false, "cylinder", "1b1d20", -101.6F, 0.32F, bz + sd * 1.1F, 0.64F, 0.34F, 0.64F, 90.0F, 90.0F, false);
         }

         this.box("e0b63a", -90.0F, 0.09F, gz, 22.0F, 0.02F, 0.24F);
         this.box("e0b63a", -98.5F, 0.09F, gz, 0.24F, 0.02F, 3.2F);

         for (int sd = -1; sd <= 1; sd += 2) {
            this.box("c8392e", -93.0F, 0.09F, gz + sd * 16.5F, 14.0F, 0.02F, 0.16F);
         }

         this.box("e3b53c", -84.0F, 0.95F, gz - 8.0F, 3.2F, 1.1F, 1.7F);
         this.box("2b2e33", -83.4F, 1.75F, gz - 8.0F, 1.4F, 0.6F, 1.5F);
         this.box("3a3d40", -84.0F, 0.35F, gz - 8.0F, 3.4F, 0.4F, 1.9F);

         for (int cart = 0; cart < 3; cart++) {
            this.box(cart % 2 == 0 ? "2f5d8a" : "8a9096", -80.0F + cart * 2.3F, 0.75F, gz - 8.0F, 1.9F, 0.7F, 1.3F);
            this.box("3a3d40", -80.0F + cart * 2.3F, 0.3F, gz - 8.0F, 2.0F, 0.24F, 1.1F);
         }

         this.put(this.world, false, "cylinder", "e8e6de", -86.0F, 1.55F, gz + 11.5F, 1.7F, 4.6F, 1.7F, 0.0F, 90.0F, false);
         this.box("c8392e", -89.2F, 1.3F, gz + 11.5F, 1.5F, 1.7F, 1.8F);
         this.box("3a3d40", -86.6F, 0.4F, gz + 11.5F, 6.6F, 0.4F, 1.7F);
         this.slab("8a9096", -92.0F, 1.2F, gz - 10.5F, 1.1F, 0.18F, 5.2F, -16.0F);
         this.box("e8e6de", -92.0F, 0.6F, gz - 10.9F, 1.5F, 0.8F, 3.2F);

         for (int n = 0; n < 4; n++) {
            this.put(this.world, false, "cylinder", "e57b25", -96.5F + n * 3.2F, 0.3F, gz + (n % 2 == 0 ? -13.5F : 13.5F), 0.3F, 0.6F, 0.3F, 0.0F, 0.0F, false);
         }
      }

      this.lmEnd(g, -119.0F, hz);
      float hgz = from + 16.0F;
      this.box("8fa0ab", -121.0F, 4.0F, hgz, 22.0F, 8.0F, 24.0F);
      this.box("a7b3bb", -121.0F, 8.6F, hgz, 22.6F, 1.2F, 24.6F);
      this.box("a7b3bb", -121.0F, 9.7F, hgz, 22.6F, 1.0F, 19.0F);
      this.box("a7b3bb", -121.0F, 10.6F, hgz, 22.6F, 0.8F, 12.0F);
      this.box("2b3138", -109.9F, 3.6F, hgz, 0.2F, 7.2F, 18.0F);

      for (int sd = -1; sd <= 1; sd += 2) {
         this.box("c5ced4", -109.75F, 3.6F, hgz + sd * 6.6F, 0.25F, 7.2F, 4.8F);
         this.box("e0b63a", -109.6F, 1.1F, hgz + sd * 6.6F, 0.06F, 0.5F, 4.8F);
      }

      for (int k = -2; k <= 2; k++) {
         this.put(this.world, false, "glass", "6f8fa3", -109.92F, 8.3F, hgz + k * 4.4F, 0.1F, 0.9F, 2.6F, 0.0F, 0.0F, false);
      }

      this.surfaceBox("asphalt", "45474b", -103.0F, 0.03F, hgz, 13.0F, 0.1F, 24.0F);
      float tz = Math.min(end - 9.0F, hz + hall * 0.5F + 9.0F);
      this.put(this.world, false, "cylinder", "c9ccc6", -104.0F, 5.5F, tz, 4.8F, 11.0F, 4.8F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", "d9dcd8", -104.0F, 16.0F, tz, 3.9F, 10.0F, 3.9F, 0.0F, 0.0F, false);
      this.box("5d6a73", -101.55F, 1.2F, tz, 0.12F, 2.3F, 1.2F);

      for (int k = 0; k < 3; k++) {
         this.put(this.world, false, "glass", "4d6877", -102.02F, 8.0F + k * 4.6F, tz, 0.1F, 1.2F, 0.8F, 0.0F, 0.0F, false);
      }

      this.put(this.world, false, "cylinder", "b9bfc4", -104.0F, 21.4F, tz, 6.6F, 0.8F, 6.6F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", "8a9096", -104.0F, 21.95F, tz, 8.6F, 0.16F, 8.6F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", "4d6877", -104.0F, 23.6F, tz, 7.4F, 3.2F, 7.4F, 0.0F, 0.0F, false);

      for (int k = 0; k < 8; k++) {
         float aa = k * 45 + 22.5F;
         this.box("d9dcd8", -104.0F + MathUtils.cosDeg(aa) * 3.72F, 23.6F, tz + MathUtils.sinDeg(aa) * 3.72F, 0.16F, 3.2F, 0.16F);
         this.box("8a9096", -104.0F + MathUtils.cosDeg(aa) * 4.2F, 22.5F, tz + MathUtils.sinDeg(aa) * 4.2F, 0.06F, 1.0F, 0.06F);
      }

      this.put(this.world, false, "cylinder", "d9dcd8", -104.0F, 25.45F, tz, 8.6F, 0.5F, 8.6F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", "c9ccc6", -104.0F, 25.95F, tz, 5.0F, 0.5F, 5.0F, 0.0F, 0.0F, false);
      this.box("8a9096", -104.0F, 28.6F, tz, 0.16F, 4.8F, 0.16F);
      this.put(this.world, false, "sphere", "ff3b30", -104.0F, 31.1F, tz, 0.5F, 0.5F, 0.5F, 0.0F, 0.0F, true);
      this.box("8a9096", -102.4F, 27.4F, tz + 1.2F, 0.07F, 2.6F, 0.07F);
      this.box("8a9096", -105.3F, 27.0F, tz - 1.4F, 0.07F, 1.8F, 0.07F);
      this.put(this.world, false, "sphere", "e8e6de", -105.6F, 26.9F, tz + 1.5F, 1.5F, 1.5F, 1.5F, 0.0F, 0.0F, false);
   }

   private float towerZ(JourneySimulation.Chunk c) {
      float len = (float)c.length;
      float hall = Math.min(len - 36.0F, 104.0F);
      return Math.min(len - 9.0F, len * 0.5F + 4.0F + hall * 0.5F + 9.0F);
   }

   private boolean jetAt(double t) {
      double taxi = 6.0;
      double arc = 5.934119456780721;
      double hold = 1.2;
      double pull = 6.0;
      double rotate = 40.0 / pull;
      float x = -30.0F;
      float y = 3.3F;
      float heading = 90.0F;
      float pitch = 0.0F;
      float speed = 9.0F;
      float z;
      if (t <= 0.0) {
         z = 30.0F + (float)taxi * 9.0F;
         speed = 0.0F;
      } else if (t < taxi) {
         z = 30.0F + (float)(taxi - t) * 9.0F;
      } else if (t < taxi + arc) {
         double a = (t - taxi) / arc * Math.PI;
         x = -47.0F + 17.0F * (float)Math.cos(a);
         z = 30.0F - 17.0F * (float)Math.sin(a);
         heading = (float)Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a)));
      } else {
         double r = t - taxi - arc - hold;
         x = -64.0F;
         heading = -90.0F;
         if (r <= 0.0) {
            z = 30.0F;
            speed = 0.0F;
         } else if (r < rotate) {
            z = 30.0F + (float)(0.5 * pull * r * r);
            speed = (float)(pull * r);
            pitch = (float)Math.max(0.0, (r - rotate + 1.3) / 1.3 * 8.0);
         } else {
            double k = r - rotate;
            if (k > 15.0) {
               return false;
            }

            z = 30.0F + (float)(0.5 * pull * rotate * rotate + (40.0 * k + 1.2 * k * k) * 0.98);
            speed = (float)(40.0 + 2.4 * k);
            y += (float)(k < 2.5 ? 1.9 * k * k : 11.875 + 9.5 * (k - 2.5));
            pitch = (float)(8.0 + Math.min(4.0, k * 2.0));
         }
      }

      this.jet[0] = x;
      this.jet[1] = y;
      this.jet[2] = z;
      this.jet[3] = heading;
      this.jet[4] = pitch;
      this.jet[5] = speed;
      return true;
   }

   private boolean planeAt(double t) {
      this.jetArrives = this.airportChunk != null && Math.floorMod(visit(this.airportChunk), 3) == 1;
      if (this.jetArrives) {
         if (!this.jetAt(26.800786123447388 - t)) {
            return false;
         } else {
            this.jetAloft = this.jet[1] > 3.31F;
            this.jetDir = -1.0F;
            this.jet[3] = this.jet[3] > 0.0F ? this.jet[3] - 180.0F : this.jet[3] + 180.0F;
            this.jet[4] = this.jetAloft ? 3.5F : 0.0F;
            return true;
         }
      } else {
         boolean there = this.jetAt(t);
         this.jetAloft = there && this.jet[1] > 3.31F;
         this.jetDir = 1.0F;
         return there;
      }
   }

   private float jetLead() {
      return this.jet[0] == -64.0F && Math.abs(Math.abs(this.jet[3]) - 90.0F) < 0.01F ? this.jetDir * this.jet[5] * 0.36F : 0.0F;
   }

   private void containerStack(long seed, float fore, float up, float side, int tiers, boolean onShip) {
      String[] box = new String[]{"a3432f", "2f5d8a", "3d7a4f", "c98a1e", "d9d9d6", "6b4a8a", "1f6f8a", "7a2f2a"};
      int lower = Math.max(1, (int)(JourneySimulation.noise(seed + 1L) * (tiers + 1)));
      String a = box[(int)(JourneySimulation.noise(seed + 2L) * box.length)];
      String b = box[(int)(JourneySimulation.noise(seed + 3L) * box.length)];
      if (onShip) {
         this.part(a, fore, up + lower * 1.3F, side, 6.0F, lower * 2.6F - 0.06F, 2.44F);
         if (tiers > lower) {
            this.part(b, fore, up + lower * 2.6F + (tiers - lower) * 1.3F, side, 6.0F, (tiers - lower) * 2.6F - 0.06F, 2.44F);
         }
      } else {
         this.box(a, fore, up + lower * 1.3F, side, 6.0F, lower * 2.6F - 0.06F, 2.44F);
         if (tiers > lower) {
            this.box(b, fore, up + lower * 2.6F + (tiers - lower) * 1.3F, side, 6.0F, (tiers - lower) * 2.6F - 0.06F, 2.44F);
         }
      }
   }

   private void harbourShip(JourneySimulation.Chunk c, float night) {
      long seed = c.seed * 3L + c.id;
      String kind = this.shipModel(c);
      CraftModels.Craft ship = this.craft(kind, 1L, night)
         .paint("hull", pick(HULLS, seed + 3L))
         .paint("boot", pick(BOOTS, seed + 7L))
         .paint("band", pick(BANDS, seed + 4L))
         .paint("deck", JourneySimulation.noise(seed + 8L) < 0.5 ? "6b4a3a" : "3f6b52")
         .paint("tank", JourneySimulation.noise(seed + 9L) < 0.6 ? "e9e4d8" : "d9c9a0")
         .paint("upper", JourneySimulation.noise(seed + 10L) < 0.6 ? "e8e9e6" : "8fb4c9")
         .spin("radar", (float)(this.simulation.time() * 45.0 % 360.0));
      if (ship.has("tier3")) {
         ship.show("tier3", JourneySimulation.noise(seed + 11L) < 0.75).show("tier4", JourneySimulation.noise(seed + 12L) < 0.45);
         this.containers(ship, seed);
      }
   }

   private void quayCrane(float x, float zFace, float top, String paint) {
      float sea = zFace + 2.2F;
      float land = zFace + 15.0F;
      float beam = top + 27.0F;

      for (int s = -1; s <= 1; s += 2) {
         this.box(paint, x + s * 6.5F, top + 13.5F, sea, 1.0F, 27.0F, 1.0F);
         this.box(paint, x + s * 6.5F, top + 13.5F, land, 1.0F, 27.0F, 1.0F);
         this.box(paint, x + s * 6.5F, top + 10.0F, (sea + land) * 0.5F, 0.6F, 0.6F, land - sea);
         this.segment(this.world, false, "box", paint, x + s * 6.5F, top + 10.3F, sea, x + s * 6.5F, top + 26.4F, land, 0.4F);
         this.box(paint, x + s * 3.2F, beam + 0.4F, zFace - 4.0F, 0.7F, 1.1F, 50.0F);
      }

      this.box(paint, x, top + 26.6F, sea, 14.0F, 1.0F, 1.0F);
      this.box(paint, x, top + 26.6F, land, 14.0F, 1.0F, 1.0F);
      this.box(paint, x, top + 10.0F, sea, 14.0F, 0.6F, 0.6F);
      this.box(paint, x, top + 35.0F, land - 3.0F, 1.2F, 16.0F, 1.2F);
      this.segment(this.world, false, "cylinder", "3a3d40", x, top + 42.6F, land - 3.0F, x, beam + 1.0F, zFace - 27.0F, 0.16F);
      this.segment(this.world, false, "cylinder", "3a3d40", x, top + 42.6F, land - 3.0F, x, beam + 1.0F, zFace + 20.0F, 0.16F);
      this.box("eef0ee", x, beam - 1.4F, zFace - 9.0F, 3.2F, 2.4F, 3.6F);
      this.put(this.world, false, "glass", "6f8fa3", x, beam - 1.9F, zFace - 10.9F, 2.6F, 1.2F, 0.1F, 0.0F, 0.0F, false);
      this.box("3a3d40", x, beam - 9.0F, zFace - 9.0F, 0.1F, 13.0F, 0.1F);
      this.box("e3b53c", x, beam - 15.6F, zFace - 9.0F, 2.6F, 0.4F, 6.3F);
      this.box("23262b", x, top + 29.2F, land + 3.0F, 6.0F, 4.0F, 4.0F);
   }

   private void harbourScenery(JourneySimulation.Chunk c, float start, float end) {
      float water = this.waterLevel();
      float top = this.quayTop();
      float face = end - 46.0F;
      float zc = end - 23.0F;
      float xc = 123.0F;
      float w = 114.0F;
      this.box("8d8a80", xc, (top + water - 2.0F) * 0.5F, zc, w, top - water + 2.0F, 46.0F);
      this.surfaceBox("asphalt", "55575a", xc, top + 0.03F, zc, w - 1.4F, 0.08F, 44.6F);
      this.box("c9ccc6", xc, top + 0.13F, face + 0.5F, w, 0.26F, 1.0F);
      this.box("e0b63a", xc, top + 0.1F, face + 2.2F, w - 4.0F, 0.02F, 0.3F);

      for (float x = 70.0F; x < 180.0F; x += 8.0F) {
         this.box("1b1d20", x, top - 1.3F, face - 0.22F, 0.9F, 2.2F, 0.44F);
         this.put(this.world, false, "cylinder", "3a3d40", x + 4.0F, top + 0.5F, face + 0.9F, 0.5F, 0.6F, 0.5F, 0.0F, 0.0F, false);
      }

      for (int rail = 0; rail < 2; rail++) {
         this.box("8a9096", xc, top + 0.1F, face + 2.2F + rail * 12.8F, w - 6.0F, 0.06F, 0.16F);
      }

      String paint = this.avenue ? "2f5d8a" : "c8552d";
      this.quayCrane(94.0F, face, top, paint);
      this.quayCrane(138.0F, face, top, paint);

      for (int col = 0; col < 12; col++) {
         for (int row = 0; row < 4; row++) {
            long s = c.seed * 7L + col * 37 + row * 11;
            if (!(JourneySimulation.noise(s + 9L) < 0.14)) {
               this.containerStack(
                  s, 75.0F + col * 7.6F, top + 0.06F, face + 21.0F + row * 2.7F + (row > 1 ? 3.4F : 0.0F), 1 + (int)(JourneySimulation.noise(s) * 3.6), false
               );
            }
         }
      }

      this.box("9fb0b8", 166.0F, top + 3.6F, end - 9.0F, 22.0F, 7.2F, 11.0F);
      this.box("7d8d95", 166.0F, top + 7.5F, end - 9.0F, 23.0F, 0.6F, 12.0F);
      this.box("3a3d40", 154.9F, top + 2.6F, end - 9.0F, 0.2F, 5.0F, 7.0F);

      for (int k = 0; k < 3; k++) {
         float lx = 78.0F + k * 44;
         this.box("8a9096", lx, top + 11.0F, end - 3.4F, 0.3F, 22.0F, 0.3F);
         this.box("5d6367", lx, top + 22.2F, end - 3.6F, 3.4F, 0.5F, 1.2F);

         for (int n = -1; n <= 1; n++) {
            this.put(this.world, false, "sphere", "fff2c8", lx + n * 1.1F, top + 21.8F, end - 4.1F, 0.6F, 0.4F, 0.6F, 0.0F, 0.0F, true);
         }
      }

      this.box("e3b53c", 118.0F, top + 1.5F, face + 17.4F, 4.2F, 2.4F, 2.6F);
      this.box("3a3d40", 121.5F, top + 3.4F, face + 17.4F, 5.5F, 0.4F, 0.5F);

      for (int k = 0; k < 2; k++) {
         this.box("d9dcd8", 84.0F + k * 61, top + 1.6F, face + 17.6F, 2.2F, 2.4F, 2.4F);
         this.box(k == 0 ? "2f5d8a" : "a3432f", 89.4F + k * 61, top + 1.9F, face + 17.6F, 6.1F, 2.6F, 2.44F);
      }
   }

   private double airportClock() {
      return this.airportChunk != null && this.airportCue == this.airportChunk.id ? this.simulation.time() - this.airportStart : 0.0;
   }

   private double harbourClock() {
      return this.harbourChunk != null && this.harbourCue == this.harbourChunk.id ? this.simulation.time() - this.harbourStart : 0.0;
   }

   private static float span(double t, double in0, double in1, double out0, double out1) {
      float a = MathUtils.clamp((float)((t - in0) / (in1 - in0)), 0.0F, 1.0F);
      float b = MathUtils.clamp((float)((t - out0) / (out1 - out0)), 0.0F, 1.0F);
      a = a * a * (3.0F - 2.0F * a);
      b = b * b * (3.0F - 2.0F * b);
      return a * (1.0F - b);
   }

   private boolean towAt(double t, float len) {
      float face = len - 46.0F;
      float x = 112.0F;
      float z = face - 7.5F;
      float off = 24.0F;
      float ax = x + 29.0F;
      float ah = 90.0F;
      float bx = x - 29.0F;
      float bh = 90.0F;
      if (t <= 0.0) {
         float bz;
         float az = bz = z - 6.5F - 14.0F;
         this.tow[0] = x;
         this.tow[1] = z;
         this.tow[2] = 0.0F;
         this.tow[3] = ax;
         this.tow[4] = az;
         this.tow[5] = ah;
         this.tow[6] = bx;
         this.tow[7] = bz;
         this.tow[8] = bh;
         return true;
      } else {
         float take = MathUtils.clamp((float)t / 2.0F, 0.0F, 1.0F);
         float pull = MathUtils.clamp((float)(t - 2.0) / 10.0F, 0.0F, 1.0F);
         pull = pull * pull * (3.0F - 2.0F * pull);
         z -= 28.0F * pull;
         float bz;
         float az = bz = z - 6.5F - 14.0F - (off - 14.0F) * take;
         double go = t - 12.0;
         if (go > 0.0) {
            float ahead = (float)(go < 8.0 ? 0.3125 * go * go : 20.0 + 5.0 * (go - 8.0));
            x += ahead;
            if (x > 330.0F) {
               return false;
            }

            float swing = MathUtils.clamp((float)go / 6.0F, 0.0F, 1.0F);
            swing = swing * swing * (3.0F - 2.0F * swing);
            ax = x + 29.0F + (39.0F + off - 29.0F) * swing;
            az = (z - 6.5F - off) * (1.0F - swing) + z * swing;
            ah = 90.0F * (1.0F - swing);
            bx = 83.0F + ahead * 0.35F;
            bh = 90.0F * (1.0F - swing);
            bz = z - 6.5F - off + swing * 6.0F;
         }

         this.tow[0] = x;
         this.tow[1] = z;
         this.tow[2] = 0.0F;
         this.tow[3] = ax;
         this.tow[4] = az;
         this.tow[5] = ah;
         this.tow[6] = bx;
         this.tow[7] = bz;
         this.tow[8] = bh;
         return true;
      }
   }

   private void setPieces() {
      this.airportChunk = this.harbourChunk = null;
      this.cut = 0.0F;
      JourneySimulation.Chunk arena = null;
      if (this.expressway) {
         double position = this.simulation.position();
         double time = this.simulation.time();

         for (JourneySimulation.Chunk c : this.simulation.chunksNear(620.0, 760.0)) {
            int lap = Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP);
            if (this.airfield(c)) {
               this.airportChunk = c;
            } else if (lap == 8 && c.terrain == JourneySimulation.Terrain.BRIDGE) {
               this.harbourChunk = c;
            }

            if (this.stadium(c) && Math.abs(position - (c.start + this.stadiumZ(c))) < 160.0) {
               arena = c;
            }
         }

         if (this.airportChunk != null) {
            for (int k = 0; k < 3; k++) {
               this.craftModels.preload(this.jetModel(this.airportChunk, k));
            }
         }

         if (this.harbourChunk != null) {
            this.craftModels.preload(this.shipModel(this.harbourChunk));
         }

         if (this.airportChunk != null && this.airportCue != this.airportChunk.id) {
            double cue = this.airportChunk.start - 45.0;
            if (position >= cue && position < cue + 230.0) {
               this.airportCue = this.airportChunk.id;
               this.airportStart = time - (position - cue) / 8.0;
            }
         }

         if (this.harbourChunk != null && this.harbourCue != this.harbourChunk.id) {
            double cue = this.harbourChunk.end() - 150.0;
            if (position >= cue && position < cue + 170.0) {
               this.harbourCue = this.harbourChunk.id;
               this.harbourStart = time - (position - cue) / 8.0;
            }
         }

         if (this.snapshot.scenic) {
            boolean busy = this.simulation.service() != JourneySimulation.Service.DRIVING && this.simulation.service() != JourneySimulation.Service.SEEKING;
            float step = (float)(time - this.cutClock);
            this.cutClock = time;
            this.cutHold = !(step < 0.0F) && !(step > 1.0F) ? MathUtils.clamp(this.cutHold + (busy ? step : -step) / 1.6F, 0.0F, 1.0F) : (busy ? 1 : 0);
            if (this.airportChunk != null && this.airportCue == this.airportChunk.id) {
               double t = this.airportClock();
               float w = span(t, 2.0, 5.0, 23.5, 27.0);
               if (w > 0.0F && this.planeAt(t)) {
                  this.cut = w;
                  this.cutLift = 3.0F;
                  this.cutBack = 0.0F;
                  this.cutWide = 0.15F;
                  this.cutPoint.set(this.jet[0], this.jet[1] + 1.0F, (float)(this.airportChunk.start - this.origin) + this.jet[2] + this.jetLead());
               }
            }

            if (this.harbourChunk != null && this.harbourCue == this.harbourChunk.id) {
               double t = this.harbourClock();
               float w = span(t, 0.5, 3.5, 15.5, 19.0);
               if (w > this.cut && this.towAt(t, (float)this.harbourChunk.length)) {
                  this.cut = w;
                  this.cutLift = 13.0F;
                  this.cutBack = 16.0F;
                  this.cutWide = 0.2F;
                  this.cutPoint.set(this.tow[0] + 4.0F, this.waterLevel() + 6.0F, (float)(this.harbourChunk.start - this.origin) + this.tow[1] - 8.0F);
               }
            }

            if (arena != null) {
               float zc = this.stadiumZ(arena);
               float w = span(position - (arena.start + zc), -105.0, -78.0, 10.0, 36.0);
               if (w > this.cut) {
                  this.cut = w;
                  this.cutLift = 14.0F;
                  this.cutBack = 8.0F;
                  this.cutWide = 0.22F;
                  this.cutPoint.set(-62.0F, 2.0F, (float)(arena.start - this.origin) + zc);
               }
            }

            this.cut = this.cut * (1.0F - this.cutHold * this.cutHold * (3.0F - 2.0F * this.cutHold));
         }
      }
   }

   private void setPieceTraffic(float night) {
      double time = this.simulation.time();
      if (this.airportChunk != null) {
         float base = (float)(this.airportChunk.start - this.origin);
         float len = (float)this.airportChunk.length;
         this.put(
            this.moving,
            true,
            "box",
            "e8e6de",
            -104.0F,
            27.0F,
            (float)(this.airportChunk.start - this.origin) + this.towerZ(this.airportChunk),
            4.4F,
            1.0F,
            0.22F,
            (float)(this.simulation.time() * 70.0 % 360.0),
            0.0F,
            false
         );
         float hall = Math.min(len - 36.0F, 104.0F);
         float hz = len * 0.5F + 4.0F;

         for (int k = 1; k <= 2; k++) {
            float gz = base + hz + (k == 1 ? -1 : 1) * Math.min(26.0F, hall * 0.27F);
            String model = this.jetModel(this.airportChunk, k);
            this.cullCenter.set(-89.0F, 3.0F, gz);
            if (this.seen(this.cullCenter, 22.0F)) {
               this.craftAt(-89.0F, this.craftModels.ride(model) + 0.08F, gz, 180.0F, 0.0F);
               this.airliner(model, 100 + k, this.airportChunk.seed * 5L + k * 13, true, false, night, time);
            }
         }

         if (this.planeAt(this.airportClock())) {
            String model = this.jetModel(this.airportChunk, 0);
            this.cullCenter.set(this.jet[0], this.jet[1], base + this.jet[2]);
            if (this.seen(this.cullCenter, 22.0F)) {
               this.craftAt(this.jet[0], this.jet[1] - 3.3F + this.craftModels.ride(model) + 0.08F, base + this.jet[2], this.jet[3], this.jet[4]);
               this.airliner(
                  model,
                  100L,
                  this.airportChunk.seed * 5L + visit(this.airportChunk),
                  this.jetArrives || this.jet[1] < 16.0F,
                  this.jetAloft || this.jet[0] == -64.0F && this.jet[5] > 0.0F,
                  night,
                  time
               );
            }
         }
      }

      if (this.harbourChunk != null && this.towAt(this.harbourClock(), (float)this.harbourChunk.length)) {
         float base = (float)(this.harbourChunk.start - this.origin);
         float water = this.waterLevel() + 0.05F;
         double t = this.harbourClock();
         this.cullCenter.set(this.tow[0], water + 6.0F, base + this.tow[1]);
         if (this.seen(this.cullCenter, 70.0F)) {
            float sx = this.tow[0];
            float sz = base + this.tow[1];
            boolean under = t > 12.0;
            this.craftAt(sx, water, sz, 0.0F);
            this.harbourShip(this.harbourChunk, night);
            if (under) {
               this.wake(-35.0F, Math.min(30.0F, (float)(t - 12.0) * 4.0F), 11.0F);
            }

            for (int kx = 0; kx < 2; kx++) {
               float tx = this.tow[3 + kx * 3];
               float tz = base + this.tow[4 + kx * 3];
               float th = this.tow[5 + kx * 3];
               this.craftAt(tx, water, tz, th);
               this.tug(200 + kx, this.harbourChunk.seed * 7L + visit(this.harbourChunk), night);
               if (t > 0.0 && (kx == 0 || t < 13.0)) {
                  this.wake(-4.5F, 7.0F, 3.6F);
               }

               boolean fast = t > 0.0 && (kx == 0 || t < 12.5);
               if (fast) {
                  double a = Math.toRadians(th);
                  float hx = tx - 3.6F * (float)Math.cos(a);
                  float hz = tz + 3.6F * (float)Math.sin(a);
                  float ex = kx == 0 ? sx + (under ? 35.5F : 27.0F) : sx - 31.0F;
                  float ez = under && kx == 0 ? sz : sz - 6.4F;
                  this.segment(this.moving, true, "cylinder", "d9d2b8", hx, water + 2.1F, hz, ex, water + 5.6F, ez, 0.14F);
               }
            }
         }
      }
   }

   private void chatter(String kind, long id, double period, double chance) {
      this.chatter(kind, id, period, chance, 1.82F * this.humanScale);
   }

   private void chatter(String kind, long id, double period, double chance, float height) {
      double t = this.simulation.time() + JourneySimulation.noise(id * 31L + 7L) * period;
      long turn = (long)Math.floor(t / period);
      double age = t - turn * period;
      if (!(age > 3.0) && !(JourneySimulation.noise(id * 131L + turn * 977L) >= chance)) {
         if (!(Math.abs(this.humanZ - (float)(this.simulation.position() - this.origin) - 8.0F) > 50.0F)) {
            this.overlays.say(this.camera, kind, Math.floorMod(id * 7L + turn * 13L, 997), this.humanX, this.humanBase + height, this.humanZ, (float)age, 3.0F);
         }
      }
   }

   private boolean beastAt(float x, float z, float base, float heading, float scale) {
      this.cullCenter.set(x, base + 0.5F, z);
      if (!this.seen(this.cullCenter, 1.6F)) {
         return false;
      } else {
         this.humanX = x;
         this.humanZ = z;
         this.humanBase = base;
         this.humanScale = scale;
         this.aim(heading);
         this.visibleBeasts++;
         return true;
      }
   }

   private void legs(String color, float half, float front, float back, float top, float width, float stride, double phase) {
      for (int k = 0; k < 4; k++) {
         float sx = k % 2 == 0 ? -half : half;
         float z = k < 2 ? front : back;
         float swing = (float)Math.sin(phase + (k != 0 && k != 3 ? Math.PI : 0.0)) * stride;
         this.humanLimb(color, sx, top, z, sx, 0.02F, z + swing, width);
      }
   }

   private void dog(long id, double phase, float speed) {
      String coat = pick(DOGS, id + 1L);
      this.humanPart("sphere", coat, 0.0F, 0.42F, -0.04F, 0.25F, 0.27F, 0.62F);
      this.humanPart("sphere", coat, 0.0F, 0.45F, 0.2F, 0.26F, 0.29F, 0.3F);
      this.humanPart("sphere", coat, 0.0F, 0.63F, 0.42F, 0.2F, 0.2F, 0.23F);
      this.humanPart("sphere", coat, 0.0F, 0.58F, 0.56F, 0.11F, 0.1F, 0.17F);
      this.humanPart("box", "1b1b1d", 0.0F, 0.6F, 0.65F, 0.05F, 0.04F, 0.04F);

      for (int s = -1; s <= 1; s += 2) {
         this.humanPart("box", "2a2420", s * 0.08F, 0.74F, 0.37F, 0.05F, 0.11F, 0.04F);
      }

      this.legs(coat, 0.085F, 0.2F, -0.24F, 0.34F, 0.065F, 0.13F * speed, phase);
      this.humanLimb(coat, 0.0F, 0.5F, -0.32F, 0.0F, 0.7F + 0.05F * (float)Math.sin(phase * 1.7), -0.45F, 0.045F);
   }

   private void goat(long id, double phase, float speed, boolean grazing) {
      String coat = pick(GOATS, id + 1L);
      String rump = JourneySimulation.noise(id + 2L) < 0.4 ? pick(GOATS, id + 3L) : coat;
      this.humanPart("sphere", coat, 0.0F, 0.58F, 0.1F, 0.3F, 0.36F, 0.5F);
      this.humanPart("sphere", rump, 0.0F, 0.58F, -0.2F, 0.3F, 0.35F, 0.46F);
      float hy = grazing ? 0.2F : 0.98F;
      float hz = grazing ? 0.62F : 0.5F;
      this.humanLimb(coat, 0.0F, 0.66F, 0.3F, 0.0F, hy - 0.04F, hz - 0.08F, 0.13F);
      this.humanPart("sphere", coat, 0.0F, hy, hz, 0.15F, 0.16F, 0.25F);

      for (int s = -1; s <= 1; s += 2) {
         this.humanLimb("3a3229", s * 0.045F, hy + 0.07F, hz - 0.05F, s * 0.07F, hy + 0.2F, hz - 0.17F, 0.03F);
         this.humanPart("box", rump, s * 0.1F, hy + 0.03F, hz - 0.08F, 0.09F, 0.04F, 0.05F);
      }

      if (!grazing) {
         this.humanLimb("efe9dc", 0.0F, hy - 0.08F, hz + 0.04F, 0.0F, hy - 0.2F, hz + 0.02F, 0.03F);
      }

      this.legs(JourneySimulation.noise(id + 4L) < 0.5 ? "2b2622" : coat, 0.1F, 0.3F, -0.3F, 0.46F, 0.06F, 0.14F * speed, phase);
      this.humanLimb(rump, 0.0F, 0.7F, -0.4F, 0.0F, 0.8F, -0.47F, 0.05F);
   }

   private void hen(long id, double phase, boolean pecking) {
      String coat = pick(HENS, id + 1L);
      this.humanPart("sphere", coat, 0.0F, 0.2F, 0.0F, 0.17F, 0.18F, 0.25F);
      this.humanPart("box", coat, 0.0F, 0.3F, -0.15F, 0.04F, 0.15F, 0.1F);
      float hy = pecking ? 0.08F : 0.37F;
      float hz = pecking ? 0.2F : 0.13F;
      this.humanLimb(coat, 0.0F, 0.26F, 0.08F, 0.0F, hy, hz, 0.06F);
      this.humanPart("sphere", coat, 0.0F, hy, hz, 0.08F, 0.08F, 0.09F);
      this.humanPart("box", "d9342b", 0.0F, hy + 0.06F, hz, 0.02F, 0.04F, 0.06F);
      this.humanPart("box", "e3a23c", 0.0F, hy - 0.005F, hz + 0.06F, 0.025F, 0.02F, 0.05F);

      for (int s = -1; s <= 1; s += 2) {
         this.humanLimb("e3a23c", s * 0.04F, 0.12F, 0.0F, s * 0.04F, 0.01F, 0.02F + (float)Math.sin(phase + s) * 0.03F, 0.018F);
      }
   }

   private void pigeon(long id, double time, boolean flying) {
      String coat = pick(PIGEONS, id + 1L);
      this.humanPart("sphere", coat, 0.0F, 0.11F, 0.0F, 0.11F, 0.11F, 0.23F);
      this.humanPart("sphere", "5a6a78", 0.0F, 0.2F, 0.1F + (flying ? 0.0F : 0.03F * (float)Math.sin(time * 7.0 + id)), 0.065F, 0.07F, 0.07F);
      if (flying) {
         float flap = (float)Math.sin(time * 19.0 + id) * 0.16F;

         for (int s = -1; s <= 1; s += 2) {
            this.humanLimb(coat, s * 0.04F, 0.13F, 0.0F, s * 0.3F, 0.13F + flap, -0.03F, 0.1F);
         }
      } else {
         this.humanPart("box", coat, 0.0F, 0.12F, -0.13F, 0.07F, 0.03F, 0.12F);
      }
   }

   private void cat(long id, double time) {
      String coat = pick(CATS, id + 1L);
      this.humanPart("sphere", coat, 0.0F, 0.2F, 0.0F, 0.16F, 0.26F, 0.2F);
      this.humanPart("sphere", coat, 0.0F, 0.43F, 0.05F, 0.13F, 0.12F, 0.12F);

      for (int s = -1; s <= 1; s += 2) {
         this.humanPart("box", coat, s * 0.04F, 0.51F, 0.05F, 0.035F, 0.05F, 0.02F);
      }

      this.humanLimb(coat, 0.0F, 0.06F, -0.1F, 0.14F + (float)Math.sin(time * 1.3 + id) * 0.12F, 0.04F, -0.26F, 0.04F);
   }

   private void beasts(float night) {
      double time = this.simulation.time();
      float hero = (float)(this.simulation.position() - this.origin);
      this.visibleBeasts = 0;

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(70.0, 110.0)) {
         if ((c.terrain == JourneySimulation.Terrain.TOWN || c.terrain == JourneySimulation.Terrain.COUNTRY) && !this.tollPlaza(c)) {
            boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
            float junction = (float)(c.stopLine() + 10.0 - c.start);
            float bridge = this.footbridgeZ(c);
            float stand = this.nightStandZ(c);
            Float plot = this.eventPlots.get(c.id);
            float event = plot == null ? Float.NaN : plot;

            for (int k = 0; k < (int)(c.length / 20.0); k++) {
               long id = c.seed * 83L + k * 419L;
               double kind = JourneySimulation.noise(id + 1L);
               int side = JourneySimulation.noise(id + 2L) < 0.5 ? -1 : 1;
               float local = 10.0F + (float)JourneySimulation.noise(id + 3L) * ((float)c.length - 20.0F);
               float z = (float)(c.start - this.origin) + local;
               if (!(Math.abs(z - hero - 10.0F) > 70.0F)
                  && (!town || !(Math.abs(local - junction) < 17.0F))
                  && !(Math.abs(local - bridge) < 7.0F)
                  && !this.nearBusStop(c, side, local, 8.0F)
                  && (side <= 0 || !this.forecourtAt(c.start + local, 26.0) && !this.nearFareBay(c, local, 15.0F))
                  && (side >= 0 || !(Math.abs(local - stand) < 7.0F) && !(Math.abs(local - event) < 21.0F) && !this.airfield(c))) {
                  float x = side * (13.0F + (float)JourneySimulation.noise(id + 4L) * 1.3F);
                  float base = 0.27F;
                  float size = 0.9F + (float)JourneySimulation.noise(id + 5L) * 0.25F;
                  if (this.avenue && kind < 0.3) {
                     float beat = 8.0F + (float)JourneySimulation.noise(id + 6L) * 6.0F;
                     double lap = 4.0F * beat / 1.25;
                     double u = (time + JourneySimulation.noise(id + 7L) * lap) % lap / lap;
                     boolean out = u < 0.5;
                     float wz = z + (float)((out ? u * 4.0 - 1.0 : 3.0 - u * 4.0) * beat);
                     float dir = out ? 1.0F : -1.0F;
                     float wx = side * 14.6F;
                     float dx = wx - side * 0.55F;
                     float dz = wz + dir * 1.15F;
                     this.cullCenter.set(wx, 1.0F, wz);
                     if (this.seen(this.cullCenter, 2.6F)) {
                        this.humanX = wx;
                        this.humanZ = wz;
                        this.humanBase = base;
                        this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.12F;
                        this.aim(out ? 0.0F : 180.0F);
                        this.figure(id, Math.floorMod(id, 61), 0.9F, (float)(time * 4.3 + id % 7L), 0);
                        this.visiblePeople++;
                        this.chatter("chat", id, 31.0, 0.2);
                        this.segment(
                           this.moving,
                           true,
                           "limb",
                           "26282a",
                           wx - side * 0.27F,
                           base + 0.95F,
                           wz + dir * 0.15F,
                           dx,
                           base + 0.58F * size,
                           dz + dir * 0.28F * size,
                           0.025F
                        );
                        if (this.beastAt(dx, dz, base, out ? 0.0F : 180.0F, size)) {
                           this.dog(id, time * 11.0, 1.0F);
                           this.chatter("dog", id + 1L, 17.0, 0.3, 0.95F);
                        }
                     }
                  } else if (this.avenue && kind < 0.62) {
                     if (!(night > 0.55F)) {
                        float alarm = MathUtils.clamp((11.0F - Math.abs(z - hero)) / 4.0F, 0.0F, 1.0F);

                        for (int i = 0; i < 6; i++) {
                           double a = i * 1.047 + JourneySimulation.noise(id + i) * 0.8;
                           float up = MathUtils.clamp(alarm * 1.5F - i * 0.07F, 0.0F, 1.0F);
                           float out = 0.35F + 0.28F * i + up * 2.4F;
                           float px = x + (float)Math.cos(a) * out * 0.6F + (float)Math.sin(time * 0.4 + i) * 0.12F * (1.0F - up);
                           float pz = z + (float)Math.sin(a) * out + (float)Math.cos(time * 0.3 + i * 2) * 0.15F * (1.0F - up);
                           if (this.beastAt(px, pz, base + up * (2.0F + i * 0.45F), (float)Math.toDegrees(a) + (float)(time * 40.0 * up), 1.0F)) {
                              this.pigeon(id + i, time, up > 0.05F);
                              if (i == 0) {
                                 this.chatter("bird", id, 23.0, 0.25, 0.45F);
                              }
                           }
                        }
                     }
                  } else if (this.avenue && kind < 0.74) {
                     if (this.beastAt(side * 15.8F, z, base, side > 0 ? -90.0F : 90.0F, size)) {
                        this.cat(id, time);
                        this.chatter("cat", id, 27.0, 0.3, 0.75F);
                     }
                  } else if (!this.avenue && kind < 0.3) {
                     int herd = 2 + (int)(JourneySimulation.noise(id + 8L) * 2.2);

                     for (int ix = 0; ix < herd; ix++) {
                        double a = id % 97L + ix * 1.7;
                        double drift = Math.cos(time * 0.07 + a * 1.3) * 0.224;
                        float px = x + (float)Math.sin(time * 0.11 + a) * 0.7F;
                        float pz = z + ix * 1.5F + (float)Math.sin(time * 0.07 + a * 1.3) * 3.2F;
                        boolean grazing = Math.abs(drift) < 0.1;
                        if (this.beastAt(px, pz, base, drift > 0.0 ? 8.0F : 172.0F, size * (ix == herd - 1 && herd > 2 ? 0.68F : 1.0F))) {
                           this.goat(id + ix * 7, pz * 8.0F, grazing ? 0.0F : 1.0F, grazing);
                           if (ix == 0) {
                              this.chatter("goat", id, 21.0, 0.3, 1.2F);
                           }
                        }
                     }
                  } else if (!this.avenue && kind < 0.6) {
                     if (!(night > 0.55F)) {
                        for (int ixx = 0; ixx < 3 + (int)(JourneySimulation.noise(id + 9L) * 2.4); ixx++) {
                           double a = id % 89L + ixx * 2.3;
                           float vx = (float)Math.cos(time * 0.5 + a) * 0.25F;
                           float vz = (float)Math.cos(time * 0.37 + a * 2.0) * 0.37F;
                           float px = x + (float)Math.sin(time * 0.5 + a) * 0.5F;
                           float pz = z + ixx * 0.7F + (float)Math.sin(time * 0.37 + a * 2.0);
                           if (this.beastAt(px, pz, base, (float)Math.toDegrees(Math.atan2(vx, vz)), 1.0F)) {
                              this.hen(id + ixx * 5, time * 9.0 + ixx, Math.sin(time * 1.7 + a) > 0.2);
                              if (ixx == 0) {
                                 this.chatter("hen", id, 19.0, 0.3, 0.6F);
                              }
                           }
                        }
                     }
                  } else if (!this.avenue && kind < 0.8) {
                     float beat = 10.0F + (float)JourneySimulation.noise(id + 6L) * 6.0F;
                     double lap = 4.0F * beat / 2.0;
                     double u = (time + JourneySimulation.noise(id + 7L) * lap) % lap / lap;
                     boolean out = u < 0.5;
                     if (this.beastAt(x, z + (float)((out ? u * 4.0 - 1.0 : 3.0 - u * 4.0) * beat), base, out ? 0.0F : 180.0F, size)) {
                        this.dog(id, time * 13.0, 1.0F);
                        this.chatter("dog", id, 19.0, 0.25, 0.95F);
                     }
                  }
               }
            }
         }
      }
   }

   private float eventZ(JourneySimulation.Chunk c) {
      if (this.expressway && c.id >= 0 && this.eventTurn(c) >= 0) {
         Float known = this.eventPlots.get(c.id);
         if (known != null) {
            return known;
         } else {
            if (this.eventPlots.size() > 48) {
               Iterator<Integer> old = this.eventPlots.keySet().iterator();

               while (old.hasNext()) {
                  if (old.next() < c.id - 64) {
                     old.remove();
                  }
               }
            }

            float found = this.findEvent(c);
            this.eventPlots.put(c.id, found);
            return found;
         }
      } else {
         return Float.NaN;
      }
   }

   private float findEvent(JourneySimulation.Chunk c) {
      boolean allowed = this.simulation.isPackBacked() ? this.simulation.eventEligible(c) : (c.id >= 0 && this.eventTurn(c) >= 0);
      if (this.expressway && allowed) {
         if ((c.terrain == JourneySimulation.Terrain.TOWN || c.terrain == JourneySimulation.Terrain.COUNTRY)
            && !this.tollPlaza(c)
            && !this.airfield(c)
            && !this.fork(c)
            && !this.forkBefore(c)) {
            float len = (float)c.length;
            float bridge = this.footbridgeZ(c);
            float stand = this.nightStandZ(c);
            double stop = JourneySimulation.busStop(c, -1);
            int plots = (int)(len / 18.0F) - 3;
            if (plots < 1) {
               return Float.NaN;
            } else {
               int from = (int)(JourneySimulation.noise(c.seed + 911L) * plots);

               for (int n = 0; n < plots; n++) {
                  float z = (1 + (from + n) % plots) * 18 + 18;
                  double wz = c.start + z;
                  if (!(z < 30.0F)
                     && !(z > len - 30.0F)
                     && (c.terrain != JourneySimulation.Terrain.TOWN || !(Math.abs(wz - (c.stopLine() + 10.0)) < 40.0))
                     && !(Math.abs(wz - stop) < 14.0)
                     && !(Math.abs(z - stand) < 22.0F)
                     && !(Math.abs(z - bridge) < 20.0F)
                     && !(this.urbanAt(wz - 9.0) < 0.16)
                     && !(this.urbanAt(wz + 9.0) < 0.16)) {
                     return z;
                  }
               }

               return Float.NaN;
            }
         } else {
            return Float.NaN;
         }
      } else {
         return Float.NaN;
      }
   }

   private int eventTurn(JourneySimulation.Chunk c) {
      return MomentDirector.legacyEventTurn(c.id, visit(c), this.simulation.profile().seed);
   }

   private int eventKind(JourneySimulation.Chunk c) {
      return MomentDirector.legacyEventKind(c.id, visit(c), this.simulation.profile().seed, FORCED_EVENT);
   }

   public String eventReport() {
      StringBuilder out = new StringBuilder();

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(700.0, 2400.0)) {
         float z = this.findEvent(c);
         if (!Float.isNaN(z)) {
            out.append(" kind=")
               .append(this.eventKind(c))
               .append(" visit=")
               .append(visit(c))
               .append(" ahead=")
               .append(Math.round(c.start + z - this.simulation.position()));
         }
      }

      return out.toString();
   }

   private void tent(float x, float z, float w, float d, float h, String a, String b) {
      for (int sx = -1; sx <= 1; sx += 2) {
         for (int sz = -1; sz <= 1; sz += 2) {
            this.box("d9dcd8", x + sx * (w * 0.5F - 0.1F), h * 0.5F + 0.15F, z + sz * (d * 0.5F - 0.1F), 0.09F, h, 0.09F);
         }
      }

      int strips = Math.max(2, Math.round(d / 1.1F));

      for (int k = 0; k < strips; k++) {
         this.box(k % 2 == 0 ? a : b, x, h + 0.2F, z - d * 0.5F + (k + 0.5F) * d / strips, w + 0.5F, 0.1F, d / strips);
      }

      this.box("f4f1e6", x + w * 0.5F + 0.25F, h + 0.02F, z, 0.05F, 0.34F, d + 0.1F);
      this.box("f4f1e6", x - w * 0.5F - 0.25F, h + 0.02F, z, 0.05F, 0.34F, d + 0.1F);
   }

   private static void mirrorX(Matrix4 m) {
      float[] v = m.val;
      v[4] = -v[4];
      v[8] = -v[8];
      v[12] = -v[12];
      v[1] = -v[1];
      v[2] = -v[2];
   }

   private void eventGround(JourneySimulation.Chunk c, float z) {
      int kind = this.eventKind(c);
      long seed = c.seed * 7L + visit(c);
      int firstPart = this.world.size;
      String a = pick(GAY, seed + 1L);
      String b = pick(GAY, seed + 2L);
      if (a.equals(b)) {
         b = "f4f1e6";
      }

      this.surfaceBox(
         kind != 4 && kind != 2 ? "paving" : "asphalt",
         kind == 4 ? "4d4f53" : (kind == 2 ? "8d8674" : (kind == 1 && !this.avenue ? "c9b98a" : "b9b39c")),
         16.2F,
         0.08F,
         z,
         14.4F,
         0.15F,
         36.0F
      );
      this.box("a59f8c", 23.5F, 0.55F, z, 0.3F, 1.0F, 36.0F);
      if (kind == 0) {
         for (int t = -1; t <= 1; t += 2) {
            float tz = z + t * 8.5F;
            this.tent(14.2F, tz, 6.4F, 7.2F, 3.0F, a, b);

            for (int k = 0; k < 2; k++) {
               float tx = 12.9F + k * 2.7F;
               float cz = tz + (k == 0 ? -1.4F : 1.4F);
               this.put(this.world, false, "cylinder", "f4f1e6", tx, 0.6F, cz, 1.3F, 0.8F, 1.3F, 0.0F, 0.0F, false);
               this.put(this.world, false, "cylinder", b, tx, 1.02F, cz, 1.36F, 0.05F, 1.36F, 0.0F, 0.0F, false);

               for (int ch = 0; ch < 5; ch++) {
                  double an = ch * 1.2566 + k;
                  this.box("f1eee4", tx + (float)Math.cos(an) * 1.05F, 0.42F, cz + (float)Math.sin(an) * 1.05F, 0.4F, 0.5F, 0.4F);
               }
            }

            for (int k = 0; k < 3; k++) {
               this.put(
                  this.world,
                  false,
                  "sphere",
                  pick(GAY, seed + t * 5 + k),
                  17.5F,
                  3.5F + k * 0.38F,
                  tz + t * 3.4F + k % 2 * 0.3F,
                  0.5F,
                  0.6F,
                  0.5F,
                  0.0F,
                  0.0F,
                  false
               );
            }

            this.box("d9dcd8", 17.5F, 1.8F, tz + t * 3.4F, 0.04F, 3.3F, 0.04F);
         }

         this.box("5a4636", 20.2F, 0.36F, z, 3.2F, 0.42F, 4.6F);

         for (int t = -1; t <= 1; t += 2) {
            this.box("1d1f22", 19.4F, 1.25F, z + t * 2.7F, 0.9F, 1.5F, 0.9F);
            this.put(this.world, false, "cylinder", "3a3d40", 19.0F, 1.3F, z + t * 2.7F, 0.06F, 0.5F, 0.5F, 0.0F, 90.0F, false);
         }

         this.box("8a9096", 20.6F, 1.0F, z, 0.9F, 0.8F, 1.6F);

         for (int k = 0; k < 14; k++) {
            this.put(
               this.world,
               false,
               "sphere",
               pick(GAY, seed + k * 3),
               17.4F,
               3.55F - 0.5F * (float)Math.sin(k / 13.0F * Math.PI),
               z - 8.5F + k * 17 / 13.0F,
               0.2F,
               0.2F,
               0.2F,
               0.0F,
               0.0F,
               true
            );
         }
      } else if (kind == 1) {
         float cx = 15.6F;
         float half = 12.5F;
         String line = "f4f1e6";
         if (this.avenue) {
            this.surfaceBox("asphalt", "3f5d6b", cx, 0.16F, z, 9.6F, 0.04F, half * 2.0F);
         } else {
            this.surfaceBox("grass", "6f9a4f", cx, 0.16F, z, 9.6F, 0.04F, half * 2.0F);
         }

         for (int t = -1; t <= 1; t += 2) {
            this.box(line, cx + t * 4.8F, 0.19F, z, 0.1F, 0.02F, half * 2.0F);
            this.box(line, cx, 0.19F, z + t * half, 9.7F, 0.02F, 0.1F);
         }

         this.box(line, cx, 0.19F, z, 9.7F, 0.02F, 0.1F);

         for (int t = -1; t <= 1; t += 2) {
            float gz = z + t * half;
            if (this.avenue) {
               this.box("8a9096", cx, 1.7F, gz + t * 0.5F, 0.14F, 3.2F, 0.14F);
               this.box("f4f1e6", cx, 3.2F, gz - t * 0.1F, 1.6F, 1.0F, 0.08F);
               this.put(this.world, false, "cylinder", "e57b25", cx, 2.9F, gz - t * 0.5F, 0.5F, 0.05F, 0.5F, 0.0F, 0.0F, false);
            } else {
               for (int post = -1; post <= 1; post += 2) {
                  this.box("f4f1e6", cx + post * 1.5F, 1.0F, gz, 0.1F, 1.7F, 0.1F);
               }

               this.box("f4f1e6", cx, 1.85F, gz, 3.1F, 0.1F, 0.1F);
            }
         }

         this.box("7a5a3a", 21.3F, 0.55F, z, 0.5F, 0.1F, 5.0F);
         this.box("5d5f5c", 21.3F, 0.3F, z - 2.0F, 0.4F, 0.45F, 0.1F);
         this.box("5d5f5c", 21.3F, 0.3F, z + 2.0F, 0.4F, 0.45F, 0.1F);

         for (int k = 0; k < 3; k++) {
            this.put(this.world, false, "sphere", pick(GAY, seed + k), 21.9F, 0.38F, z - 1.5F + k * 1.4F, 0.7F, 0.4F, 0.45F, 0.0F, 0.0F, false);
         }
      } else if (kind == 2) {
         this.box("3a2f25", 13.2F, 0.17F, z, 1.9F, 0.03F, 15.0F);

         for (int k = 0; k < 7; k++) {
            this.put(
               this.world,
               false,
               "sphere",
               k % 2 == 0 ? "7a5f44" : "8a6c4c",
               15.0F + (float)JourneySimulation.noise(seed + k) * 0.7F,
               0.35F,
               z - 6.5F + k * 2.2F,
               2.0F,
               1.1F + (float)JourneySimulation.noise(seed + k * 3) * 0.6F,
               2.4F,
               0.0F,
               0.0F,
               false
            );
         }

         for (int k = 0; k < 8; k++) {
            float bz = z - 8.4F + k * 2.4F;
            this.box("d9dcd8", 11.5F, 0.6F, bz, 0.07F, 0.9F, 0.07F);

            for (int st = 0; st < 4; st++) {
               this.box(st % 2 == 0 ? "d94a36" : "f4f1e6", 11.5F, 0.92F, bz + 0.3F + st * 0.6F, 0.06F, 0.22F, 0.6F);
            }
         }

         for (int k = 0; k < 9; k++) {
            float cz = z - 9.5F + k * 2.4F;
            this.put(this.world, false, "cone", "e57b25", 10.3F, 0.5F, cz, 0.42F, 0.7F, 0.42F, 0.0F, 0.0F, false);
            this.box("f4f1e6", 10.3F, 0.5F, cz, 0.26F, 0.1F, 0.26F);
         }

         float ez = z + 4.5F;

         for (int tx = -1; tx <= 1; tx += 2) {
            this.box("26282a", 16.9F + tx * 1.05F, 0.5F, ez, 0.6F, 0.7F, 3.5F);
         }

         this.box("e3b53c", 16.9F, 1.3F, ez, 2.3F, 0.9F, 2.9F);
         this.box("2a3640", 16.4F, 2.3F, ez + 0.5F, 1.1F, 1.2F, 1.3F);
         this.box("c79a2a", 16.9F, 1.5F, ez - 1.6F, 2.2F, 1.0F, 0.6F);

         for (int k = 0; k < 4; k++) {
            this.put(this.world, false, "cylinder", "6f8fa3", 19.2F + k % 2 * 0.75F, 0.55F + k / 2 * 0.68F, z - 7.5F, 0.7F, 6.0F, 0.7F, 0.0F, 90.0F, false);
         }

         this.put(this.world, false, "cylinder", "8b6b45", 20.0F, 1.0F, z - 1.5F, 1.7F, 1.0F, 1.7F, 90.0F, 90.0F, false);
         this.put(this.world, false, "cylinder", "26282a", 20.0F, 1.0F, z - 1.5F, 0.9F, 1.1F, 0.9F, 90.0F, 90.0F, false);
         this.box("d7c9a0", 20.4F, 1.5F, z + 12.0F, 2.6F, 2.6F, 6.0F);
         this.box("5d6a73", 19.08F, 1.7F, z + 12.8F, 0.06F, 1.1F, 1.6F);
         this.box("b9bfc4", 20.4F, 2.86F, z + 12.0F, 2.9F, 0.12F, 6.3F);
         this.box("3d7a4f", 17.6F, 0.7F, z + 13.5F, 1.2F, 1.0F, 1.8F);
      } else if (kind == 3) {
         for (int row = 0; row < 2; row++) {
            for (int k = 0; k < 4; k++) {
               float tx = 12.6F + row * 6.2F;
               float tz = z - 12.6F + k * 8.4F;
               long ss = seed + row * 31 + k * 7;
               this.tent(tx, tz, 3.0F, 4.2F, 2.5F, pick(GAY, ss), "f4f1e6");
               this.box("8b6b45", tx, 0.95F, tz, 1.3F, 0.08F, 3.4F);
               this.box("6d5335", tx, 0.5F, tz, 1.1F, 0.9F, 3.2F);

               for (int g = 0; g < 6; g++) {
                  this.put(
                     this.world,
                     false,
                     "sphere",
                     pick(GAY, ss + g * 5),
                     tx - 0.3F + g % 2 * 0.6F,
                     1.2F,
                     tz - 1.2F + g / 2 * 1.2F,
                     0.5F,
                     0.4F,
                     0.5F,
                     0.0F,
                     0.0F,
                     false
                  );
               }
            }
         }

         for (int line = 0; line < 3; line++) {
            for (int k = 0; k < 16; k++) {
               this.put(
                  this.world,
                  false,
                  "sphere",
                  k % 2 == 0 ? "ffe9a8" : pick(GAY, seed + k),
                  15.7F + (line - 1) * 2.0F,
                  3.3F - 0.35F * (float)Math.sin(k / 15.0F * Math.PI),
                  z - 14.0F + k * 28 / 15.0F,
                  0.18F,
                  0.18F,
                  0.18F,
                  0.0F,
                  0.0F,
                  true
               );
            }
         }

         for (int end = -1; end <= 1; end += 2) {
            for (int line = -1; line <= 1; line++) {
               this.box("8a9096", 15.7F + line * 2.0F, 1.75F, z + end * 14.2F, 0.08F, 3.3F, 0.08F);
            }
         }
      } else if (kind == 4) {
         for (int k = 0; k <= 6; k++) {
            this.box("f4f1e6", 12.6F, 0.165F, z - 10.5F + k * 3.5F, 5.0F, 0.02F, 0.1F);
            this.box("f4f1e6", 19.0F, 0.165F, z - 10.5F + k * 3.5F, 5.0F, 0.02F, 0.1F);
         }

         for (int post = 0; post < 3; post++) {
            this.box("8a9096", 10.0F, 2.0F, z - 13.0F + post * 13, 0.08F, 3.8F, 0.08F);
         }

         for (int k = 0; k < 26; k++) {
            this.box(
               pick(GAY, seed + k),
               10.0F,
               3.75F - 0.45F * (float)Math.abs(Math.sin(k / 26.0F * 2.0F * Math.PI)),
               z - 13.0F + k * 1.0F + 0.5F,
               0.03F,
               0.4F,
               0.36F
            );
         }

         this.box("e8e6de", 21.4F, 1.45F, z - 14.2F, 2.8F, 2.7F, 4.2F);
         this.box(a, 21.4F, 2.9F, z - 14.2F, 3.1F, 0.22F, 4.5F);
         this.box("2a3640", 19.96F, 1.7F, z - 14.2F, 0.06F, 1.1F, 2.6F);
         this.box("d9dcd8", 10.4F, 2.2F, z + 15.5F, 0.14F, 4.2F, 0.14F);
         this.box(a, 10.4F, 3.7F, z + 15.5F, 0.2F, 1.3F, 2.6F);
         this.box("f4f1e6", 10.28F, 3.7F, z + 15.5F, 0.02F, 0.5F, 1.8F);
      } else {
         float wz = z - 7.5F;
         float wx = 17.2F;

         for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
               this.segment(this.world, false, "cylinder", "d9dcd8", wx + sx * 1.1F, 7.2F, wz, wx + sx * 1.5F, 0.15F, wz + sz * 3.4F, 0.22F);
            }
         }

         this.box("8a9096", wx, 0.3F, wz, 3.6F, 0.3F, 7.6F);
         this.box(a, wx + 2.2F, 0.9F, wz + 4.6F, 1.4F, 1.5F, 1.4F);
         float rz = z + 8.5F;
         float rxm = 14.6F;
         this.put(this.world, false, "cylinder", "c9b98a", rxm, 0.4F, rz, 6.2F, 0.5F, 6.2F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", "d9dcd8", rxm, 2.2F, rz, 0.5F, 3.6F, 0.5F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cone", a, rxm, 4.6F, rz, 7.0F, 1.7F, 7.0F, 0.0F, 0.0F, false);
         this.put(this.world, false, "cylinder", b, rxm, 3.75F, rz, 6.9F, 0.3F, 6.9F, 0.0F, 0.0F, false);
         this.tent(20.6F, z + 3.0F, 2.6F, 3.4F, 2.5F, b, "f4f1e6");
         this.box("8b6b45", 20.6F, 0.9F, z + 3.0F, 1.2F, 0.9F, 2.8F);

         for (int k = 0; k < 5; k++) {
            this.put(
               this.world, false, "sphere", pick(GAY, seed + k * 7), 20.9F + k % 2 * 0.3F, 2.6F + k * 0.3F, z + 5.2F, 0.5F, 0.62F, 0.5F, 0.0F, 0.0F, false
            );
         }

         this.box("d9dcd8", 21.0F, 1.4F, z + 5.2F, 0.04F, 2.6F, 0.04F);
      }

      for (int i = firstPart; i < this.world.size; i++) {
         mirrorX(((ModelInstance)this.world.get(i)).transform);
      }

      for (int tx = -1; tx <= 1; tx += 2) {
         this.cityBlock(-31.0F, z + tx * 9, 15.5F, 10.5F, 2 + (int)(JourneySimulation.noise(seed + tx * 5 + 40L) * 3.0), seed + tx * 17 + 50L, -90.0F, false);
      }
   }

   private void eventPerson(long id, float x, float z, float heading, boolean moving, double time) {
      this.cullCenter.set(-(x + 5.3F), 1.0F, z);
      if (this.seen(this.cullCenter, 2.5F)) {
         this.humanX = x + 5.3F;
         this.humanZ = z;
         this.humanBase = 0.16F;
         this.humanScale = 0.93F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.13F;
         this.aim(heading);
         this.figure(id, Math.floorMod(id * 7L, 61), moving ? 1.0F : 0.0F, (float)(time * 6.4 + id), 0);
         this.visiblePeople++;
         if (this.eventSays != null) {
            this.humanX = -this.humanX;
            this.chatter(this.eventSays, id, 14.0, 0.26);
            this.humanX = -this.humanX;
         }
      }
   }

   private void eventLife(float night) {
      double time = this.simulation.time();

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(150.0, 260.0)) {
         Float built = this.eventPlots.get(c.id);
         if (built != null && !Float.isNaN(built)) {
            float z = (float)(c.start - this.origin) + built;
            int kind = this.eventKind(c);
            long seed = c.seed * 7L + visit(c);
            long who = c.id * 4096;
            this.cullCenter.set(-21.3F, 3.0F, z);
            if (this.seen(this.cullCenter, 26.0F)) {
               int firstPart = this.moving.size;
               this.eventSays = kind == 0 ? "party" : (kind == 1 ? "match" : (kind == 2 ? "work" : (kind == 3 ? "hawk" : (kind == 4 ? "deal" : "fun"))));
               if (kind == 0) {
                  for (int k = 0; k < 7; k++) {
                     double a = time * (0.5 + k * 0.07) + k * 2.1;
                     float px = 15.4F + k % 3 * 1.5F + (float)Math.sin(a) * 0.5F;
                     float pz = z - 2.2F + k / 3 * 2.0F + (float)Math.cos(a * 1.3) * 0.5F;
                     this.eventPerson(who + k, px, pz, (float)(Math.sin(time * 1.7 + k) * 70.0 + 90.0), true, time * 1.3);
                  }

                  for (int k = 0; k < 6; k++) {
                     float px = 11.4F + k % 2 * 0.9F;
                     float pz = z + (k < 3 ? -8.5F : 8.5F) + (k % 3 - 1) * 2.6F;
                     this.eventPerson(who + 20L + k, px, pz, k % 2 == 0 ? 90.0F : -90.0F, false, time);
                  }

                  this.eventPerson(who + 40L, 20.3F, z - 0.6F, -90.0F, true, time * 0.8);
                  this.eventPerson(who + 41L, 20.3F, z + 0.9F, -90.0F, false, time);
               } else if (kind == 1) {
                  float cx = 15.6F;
                  float bx = cx + (float)Math.sin(time * 0.83) * 3.6F;
                  float bz = z + (float)Math.sin(time * 0.47 + 1.0) * 10.5F;
                  this.put(
                     this.moving,
                     true,
                     "sphere",
                     this.avenue ? "c9722a" : "f4f1e6",
                     bx + 5.3F,
                     (this.avenue ? 0.5F : 0.3F) + (this.avenue ? Math.abs((float)Math.sin(time * 5.5)) * 0.9F : 0.0F),
                     bz,
                     0.36F,
                     0.36F,
                     0.36F,
                     0.0F,
                     0.0F,
                     false
                  );

                  for (int k = 0; k < 8; k++) {
                     float hx = cx + (k % 2 * 2 - 1) * (1.4F + k / 4 * 1.2F);
                     float hz = z + (k / 2 % 4 - 1.5F) * 5.5F;
                     float pull = 0.38F + k % 3 * 0.12F;
                     float px = hx + (bx - hx) * pull + (float)Math.sin(time * 1.1 + k) * 0.5F;
                     float pz = hz + (bz - hz) * pull + (float)Math.cos(time * 0.9 + k * 2) * 0.6F;
                     this.eventPerson(who + k, px, pz, (float)Math.toDegrees(Math.atan2(bx - px, bz - pz)), true, time * 1.5);
                  }

                  for (int k = 0; k < 5; k++) {
                     this.eventPerson(who + 20L + k, 10.3F + k % 2 * 0.5F, z - 6.0F + k * 3.0F, -90.0F, false, time);
                  }
               } else if (kind == 2) {
                  float ez = z + 4.5F;
                  double dig = time * 0.55;
                  float reach = (float)Math.sin(dig);
                  float lift = (float)Math.sin(dig + 1.2);
                  float px = 21.5F;
                  float py = 1.9F;
                  float ex = px - 1.6F - 0.5F * reach;
                  float ey = 3.4F + 0.5F * lift;
                  float tx = px - 3.1F - 0.4F * reach;
                  float ty = 0.9F - 0.7F * reach + 0.3F * lift;
                  this.segment(this.moving, true, "cylinder", "e3b53c", px, py, ez, ex, ey, ez, 0.34F);
                  this.segment(this.moving, true, "cylinder", "e3b53c", ex, ey, ez, tx, ty, ez, 0.26F);
                  this.put(this.moving, true, "box", "3a3d40", tx - 0.1F, ty - 0.3F, ez, 0.8F, 0.6F, 0.9F, 0.0F, 0.0F, false);
                  this.eventPerson(who + 1L, 12.2F, z - 3.5F + (float)Math.sin(time * 0.3) * 0.3F, -90.0F, false, time);
                  this.eventPerson(who + 2L, 14.0F, z - 0.8F, 60.0F, false, time);
                  float walk = (float)(time * 0.9 % 16.0);
                  float wz = walk < 8.0F ? z - 8.0F + walk * 1.6F : z + 4.8F - (walk - 8.0F) * 1.6F;
                  this.eventPerson(who + 3L, 18.1F, wz, walk < 8.0F ? 0.0F : 180.0F, true, time);
                  this.eventPerson(who + 4L, 18.9F, z + 9.5F, -90.0F, false, time);
                  if (night > 0.3F) {
                     for (int k = 0; k < 8; k += 2) {
                        if ((time * 1.4 + k) % 1.0 < 0.5) {
                           this.put(this.moving, true, "sphere", "ffb23a", 16.8F, 1.2F, z - 8.4F + k * 2.4F, 0.24F, 0.24F, 0.24F, 0.0F, 0.0F, true);
                        }
                     }
                  }
               } else if (kind == 3) {
                  for (int kx = 0; kx < 10; kx++) {
                     double run = (time * (0.75 + kx * 0.05) + kx * 5.9) % 56.0;
                     boolean up = run < 28.0;
                     float pz = z - 14.0F + (float)(up ? run : 56.0 - run);
                     float px = 15.7F + (up ? -0.9F : 0.9F) + (float)Math.sin(kx * 1.7) * 0.4F;
                     this.eventPerson(who + kx, px, pz, up ? 0.0F : 180.0F, true, time);
                  }

                  for (int kx = 0; kx < 4; kx++) {
                     this.eventPerson(who + 20L + kx, kx < 2 ? 11.6F : 19.8F, z - 12.6F + (kx % 2 * 2 + kx / 2) * 8.4F, kx < 2 ? 90.0F : -90.0F, false, time);
                  }
               } else if (kind == 4) {
                  for (int kx = 0; kx < 10; kx++) {
                     long id = seed * 31L + kx;
                     if (!(JourneySimulation.noise(id + 5L) < 0.12)) {
                        float px = (kx < 5 ? 12.6F : 19.0F) + 5.3F;
                        float pz = z - 8.75F + kx % 5 * 3.5F;
                        this.cullCenter.set(-px, 1.0F, pz);
                        if (this.seen(this.cullCenter, 4.0F)) {
                           this.moving
                              .add(
                                 this.vehicles
                                    .pose(
                                       -400000L - (c.id * 16L + kx),
                                       (int)(JourneySimulation.noise(id + 1L) * 3.0),
                                       pick(PARKED_PAINT, id + 2L),
                                       px,
                                       pz,
                                       -90.0F,
                                       0.0,
                                       0.0F,
                                       0.0F,
                                       false,
                                       0.0F,
                                       false,
                                       0.0F,
                                       0.0F,
                                       0.0F,
                                       Math.abs(pz - (float)(this.simulation.position() - this.origin))
                                    )
                              );
                        }
                     }
                  }

                  float walk = (float)(time * 0.7 % 24.0);
                  float wz = walk < 12.0F ? z - 9.0F + walk * 1.5F : z + 9.0F - (walk - 12.0F) * 1.5F;
                  this.eventPerson(who + 1L, 15.8F, wz, walk < 12.0F ? 0.0F : 180.0F, true, time);
                  this.eventPerson(who + 2L, 15.2F, wz - 1.1F, walk < 12.0F ? 0.0F : 180.0F, true, time + 0.4);
                  this.eventPerson(who + 3L, 19.6F, z - 12.0F, -90.0F, false, time);
               } else {
                  float wz = z - 7.5F;
                  float wx = 22.5F;
                  float hub = 7.2F;
                  float r = 5.9F;
                  double turn = time * 0.16;

                  for (int kxx = 0; kxx < 12; kxx++) {
                     double a0 = turn + kxx * Math.PI / 6.0;
                     double a1 = a0 + (Math.PI / 6);
                     float y0 = hub + r * (float)Math.sin(a0);
                     float z0 = wz + r * (float)Math.cos(a0);
                     float y1 = hub + r * (float)Math.sin(a1);
                     float z1 = wz + r * (float)Math.cos(a1);

                     for (int sx = -1; sx <= 1; sx += 2) {
                        this.segment(this.moving, true, "cylinder", "e8e6de", wx + sx * 0.55F, y0, z0, wx + sx * 0.55F, y1, z1, 0.12F);
                     }

                     if (kxx % 2 == 0) {
                        this.segment(this.moving, true, "cylinder", "c8cdd0", wx, hub, wz, wx, y0, z0, 0.09F);
                        this.put(this.moving, true, "box", GAY[kxx / 2 % GAY.length], wx, y0 - 0.75F, z0, 1.0F, 0.9F, 1.1F, 0.0F, 0.0F, false);
                        this.put(this.moving, true, "box", "f4f1e6", wx, y0 - 0.2F, z0, 1.1F, 0.08F, 1.2F, 0.0F, 0.0F, false);
                        if (night > 0.3F) {
                           this.put(this.moving, true, "sphere", "ffe9a8", wx + 0.62F, y0, z0, 0.26F, 0.26F, 0.26F, 0.0F, 0.0F, true);
                        }
                     }
                  }

                  this.put(this.moving, true, "cylinder", "8a9096", wx, hub, wz, 0.7F, 1.5F, 0.7F, 0.0F, 90.0F, false);
                  float rz = z + 8.5F;
                  float rxm = 19.900002F;

                  for (int kxx = 0; kxx < 6; kxx++) {
                     double a = time * 0.7 + kxx * Math.PI / 3.0;
                     float hx = rxm + (float)Math.cos(a) * 2.3F;
                     float hz = rz + (float)Math.sin(a) * 2.3F;
                     float bob = 1.35F + (float)Math.sin(time * 2.2 + kxx * 2) * 0.25F;
                     this.put(this.moving, true, "box", GAY[kxx * 3 % GAY.length], hx, bob, hz, 0.4F, 0.6F, 1.1F, (float)Math.toDegrees(-a), 0.0F, false);
                     this.put(this.moving, true, "box", "d9dcd8", hx, 2.2F, hz, 0.05F, 2.6F, 0.05F, 0.0F, 0.0F, false);
                  }

                  for (int kxx = 0; kxx < 8; kxx++) {
                     double run = (time * (0.6 + kxx * 0.06) + kxx * 4.4) % 40.0;
                     boolean up = run < 20.0;
                     float pz = z - 9.0F + (float)(up ? run : 40.0 - run);
                     float px = 11.2F + kxx % 2 * 0.9F;
                     this.eventPerson(who + kxx, px, pz, up ? 0.0F : 180.0F, true, time);
                  }

                  for (int kxx = 0; kxx < 4; kxx++) {
                     this.eventPerson(who + 20L + kxx, 19.2F - kxx * 0.75F, z + 3.2F, 90.0F, false, time);
                  }
               }

               for (int i = firstPart; i < this.moving.size; i++) {
                  mirrorX(((ModelInstance)this.moving.get(i)).transform);
               }
            }
         }
      }
   }

   private float fareBayZ(JourneySimulation.Chunk c) {
      double s = this.simulation.fareSpot(c);
      return Double.isNaN(s) ? Float.NaN : (float)(s - c.start);
   }

   private boolean nearFareBay(JourneySimulation.Chunk c, float z, float clearance) {
      float bay = this.fareBayZ(c);
      return !Float.isNaN(bay) && Math.abs(z - bay) < clearance;
   }

   private void forecourt(float z, long seed, int venue) {
      String band = this.avenue ? "1f4f8f" : "2f7d58";
      String accent = this.avenue ? "e3b53c" : "f2c230";
      String road = this.simulation.profile().roadColor;
      this.box("b9b6aa", 23.0F, 0.03F, z - 3.0F, 29.0F, 0.2F, 48.0F);
      this.surfaceBox("asphalt", "4d4f53", 23.2F, 0.16F, z - 3.0F, 28.2F, 0.12F, 47.2F);
      this.surfaceBox("asphalt", road, 7.3F, 0.2F, z - 35.0F, 2.9F, 0.16F, 22.0F);
      this.surfaceBox("asphalt", road, 9.4F, 0.2F, z - 35.0F, 1.8F, 0.16F, 6.0F);
      this.surfaceBox("asphalt", road, 10.45F, 0.2F, z - 29.5F, 3.9F, 0.16F, 5.0F);
      this.surfaceBox("asphalt", road, 7.3F, 0.2F, z + 14.5F, 2.9F, 0.16F, 11.0F);

      for (float az : new float[]{z - 21.0F, z + 4.0F}) {
         float ax = az < z ? 12.2F : 14.2F;
         float turn = az < z ? -14.0F : 22.0F;
         this.put(this.world, false, "box", "dedcc4", ax, 0.228F, az, 0.22F, 0.02F, 2.2F, turn, 0.0F, false);
         float tx = ax + MathUtils.sinDeg(turn) * 1.15F;
         float tz = az + MathUtils.cosDeg(turn) * 1.15F;

         for (int s = -1; s <= 1; s += 2) {
            float head = turn + s * 38;
            this.put(
               this.world,
               false,
               "box",
               "dedcc4",
               tx - MathUtils.sinDeg(head) * 0.45F,
               0.228F,
               tz - MathUtils.cosDeg(head) * 0.45F,
               0.22F,
               0.02F,
               1.0F,
               head,
               0.0F,
               false
            );
         }
      }

      this.box("a6a994", 9.1F, 0.3F, z - 5.5F, 1.3F, 0.34F, 25.0F);
      this.box("3d6b3a", 9.1F, 0.62F, z - 5.5F, 1.0F, 0.5F, 24.6F);

      for (int k = 0; k < 6; k++) {
         this.put(
            this.world,
            false,
            "sphere",
            k % 2 == 0 ? "4d7f45" : "3d6b3a",
            9.1F,
            0.95F,
            z - 16.0F + k * 4.3F + (float)JourneySimulation.noise(seed + k * 3) * 1.2F,
            1.1F,
            0.8F,
            1.3F,
            0.0F,
            0.0F,
            false
         );
      }

      if (venue == 0) {
         this.box("d9dcd8", 9.1F, 4.1F, z - 14.0F, 0.5F, 7.4F, 2.4F);
         this.box(band, 9.1F, 7.2F, z - 14.0F, 0.62F, 1.5F, 2.6F);
         this.put(this.world, false, "sphere", accent, 9.1F, 7.2F, z - 14.0F, 0.7F, 0.9F, 0.9F, 0.0F, 0.0F, false);

         for (int k = 0; k < 3; k++) {
            this.put(this.world, false, "glass", k == 2 ? "7fe0a0" : "f4f6ff", 9.1F, 5.6F - k * 1.05F, z - 14.0F, 0.64F, 0.7F, 1.9F, 0.0F, 0.0F, false);
         }
      }

      for (float bx : new float[]{15.5F, 20.5F}) {
         this.box("3f8f63", bx, 0.225F, z + 0.2F, 3.1F, 0.02F, 6.6F);

         for (int s = -1; s <= 1; s += 2) {
            this.box("dedcc4", bx + s * 1.55F, 0.23F, z + 0.2F, 0.1F, 0.02F, 6.6F);
            this.box("dedcc4", bx, 0.23F, z + 0.2F + s * 3.3F, 3.2F, 0.02F, 0.1F);
         }
      }

      this.box("eef0ee", 18.0F, 1.2F, z + 2.2F, 0.46F, 1.95F, 0.7F);
      this.box("3f8f63", 18.0F, 2.24F, z + 2.2F, 0.56F, 0.16F, 0.8F);

      for (int s = -1; s <= 1; s += 2) {
         this.put(this.world, false, "glass", "7fe0a0", 18.0F + s * 0.24F, 1.62F, z + 2.2F, 0.03F, 0.34F, 0.36F, 0.0F, 0.0F, false);
      }

      for (int k = -1; k <= 1; k += 2) {
         this.put(this.world, false, "cylinder", "e3b53c", 18.0F, 0.6F, z + 2.2F + k * 0.95F, 0.2F, 0.8F, 0.2F, 0.0F, 0.0F, false);
      }

      this.box("8a9096", 18.0F, 3.3F, z + 4.4F, 0.14F, 6.2F, 0.14F);
      this.put(this.world, false, "sphere", "f1d49b", 18.0F, 6.45F, z + 4.4F, 0.7F, 0.24F, 0.7F, 0.0F, 0.0F, true);
      float kx = 22.6F;
      float kz = z - 6.5F;
      this.box("e8e6de", kx, 1.45F, kz, 2.2F, 2.5F, 2.4F);
      this.box(band, kx, 2.8F, kz, 2.5F, 0.22F, 2.7F);
      this.box("2b2e33", kx - 1.12F, 1.75F, kz, 0.06F, 0.9F, 1.7F);
      this.box("c9b98a", kx - 1.3F, 1.22F, kz, 0.5F, 0.08F, 2.0F);

      for (int k = 0; k < 4; k++) {
         this.put(this.world, false, "box", k % 2 == 0 ? accent : "f4f1e6", kx - 1.75F, 2.5F, kz - 0.9F + k * 0.6F, 1.3F, 0.06F, 0.6F, 0.0F, -14.0F, false);
      }

      this.box("8a9096", kx - 2.35F, 1.3F, kz - 1.15F, 0.06F, 2.2F, 0.06F);
      this.box("8a9096", kx - 2.35F, 1.3F, kz + 1.15F, 0.06F, 2.2F, 0.06F);
      this.put(this.world, false, "cylinder", "6f7378", kx - 2.2F, 0.72F, kz + 2.6F, 0.7F, 1.0F, 0.7F, 0.0F, 0.0F, false);
      this.put(this.world, false, "cylinder", "c9b98a", kx - 2.2F, 1.25F, kz + 2.6F, 0.9F, 0.06F, 0.9F, 0.0F, 0.0F, false);
      this.box("2f5d50", kx + 0.2F, 0.68F, kz - 2.4F, 0.7F, 0.95F, 0.7F);
      if (venue > 0) {
         this.venueBuilding(z, seed, venue);
      } else {
         for (int k = 0; k <= 6; k++) {
            this.box("dedcc4", 33.8F, 0.228F, z - 25.0F + k * 3.3F, 5.2F, 0.02F, 0.11F);
         }

         float cz = z + 13.5F;
         this.box("eef0ee", 21.5F, 5.95F, cz, 12.2F, 0.75F, 13.0F);
         this.box(band, 21.5F, 5.95F, cz, 12.3F, 0.42F, 13.1F);
         this.box(accent, 21.5F, 5.68F, cz, 12.3F, 0.1F, 13.1F);
         this.box("d6d8d4", 21.5F, 6.36F, cz, 11.5F, 0.08F, 12.2F);

         for (int a = 0; a < 4; a++) {
            for (int b = 0; b < 3; b++) {
               float px = 21.5F + (a - 1.5F) * 2.8F;
               float pz = cz - 3.9F + b * 3.9F;
               this.box("1c2c4a", px, 6.46F, pz, 2.5F, 0.1F, 3.5F);
               this.box("31466e", px, 6.52F, pz, 2.36F, 0.02F, 0.05F);
               this.box("31466e", px, 6.52F, pz, 0.05F, 0.02F, 3.36F);
            }
         }

         for (int a = -1; a <= 1; a += 2) {
            for (int b = -1; b <= 1; b++) {
               this.put(this.world, false, "glass", "fff2c8", 21.5F + a * 3.5F, 5.55F, cz + b * 4, 2.2F, 0.06F, 0.7F, 0.0F, 0.0F, false);
            }
         }

         this.surfaceBox("paving", "b9b8ad", 21.5F, 0.2F, cz, 11.4F, 0.06F, 11.6F);

         for (float px : new float[]{18.0F, 25.0F}) {
            for (int b = -1; b <= 1; b += 2) {
               this.box("d9dcd8", px, 2.8F, cz + b * 4.4F, 0.5F, 5.6F, 0.5F);
            }

            this.box("9aa0a2", px, 0.33F, cz, 1.3F, 0.24F, 6.2F);

            for (int b = -1; b <= 1; b += 2) {
               this.box("eef0ee", px, 1.25F, cz + b * 1.6F, 0.8F, 1.7F, 0.6F);
               this.box(band, px, 2.16F, cz + b * 1.6F, 0.86F, 0.3F, 0.66F);
               this.put(this.world, false, "glass", "9fd7ff", px, 1.5F, cz + b * 1.6F, 0.84F, 0.4F, 0.3F, 0.0F, 0.0F, false);
               this.box("1b1d20", px, 1.0F, cz + b * 1.6F, 0.9F, 0.5F, 0.12F);
            }

            this.put(this.world, false, "cylinder", "e3b53c", px, 0.6F, cz - 3.5F, 0.22F, 0.8F, 0.22F, 0.0F, 0.0F, false);
            this.put(this.world, false, "cylinder", "e3b53c", px, 0.6F, cz + 3.5F, 0.22F, 0.8F, 0.22F, 0.0F, 0.0F, false);
         }

         this.box("e8e6de", 33.3F, 2.3F, cz, 6.0F, 4.2F, 12.6F);
         this.box(band, 33.3F, 4.6F, cz, 6.4F, 0.5F, 13.0F);
         this.put(this.world, false, "glass", "9fc4d6", 30.25F, 2.0F, cz, 0.1F, 2.6F, 10.0F, 0.0F, 0.0F, false);
         this.box("1b1d20", 30.2F, 1.2F, cz + 2.6F, 0.12F, 2.3F, 1.4F);
         this.box("9aa0a2", 34.2F, 5.2F, cz - 2.5F, 1.6F, 0.7F, 1.6F);
         this.box("9aa0a2", 32.6F, 5.1F, cz + 3.0F, 1.1F, 0.5F, 2.2F);
         this.box("6f7378", 29.6F, 0.9F, cz - 5.3F, 0.6F, 1.3F, 0.6F);
         this.box("3a7bd5", 29.6F, 0.75F, cz + 5.3F, 0.7F, 1.0F, 1.2F);

         for (float lz : new float[]{z - 22.0F, z - 9.0F}) {
            this.box("8a9096", 30.4F, 3.3F, lz, 0.14F, 6.2F, 0.14F);
            this.put(this.world, false, "sphere", "f1d49b", 30.4F, 6.45F, lz, 0.7F, 0.24F, 0.7F, 0.0F, 0.0F, true);
         }
      }
   }

   private void stationVehicles() {
      for (JourneySimulation.Chunk c : this.simulation.chunksNear(90.0, 170.0)) {
         JourneySimulation.Station s = c.station();
         if (s != null) {
            float z = (float)(s.position - this.origin);
            float cz = z + 13.5F;
            long seed = c.seed + s.id * 31L;
            float[][] at = new float[][]{
               {20.5F, z + 0.2F, 0.0F},
               {20.1F, cz - 1.2F, 0.0F},
               {22.9F, cz + 1.5F, 0.0F},
               {27.2F, cz - 0.6F, 180.0F},
               {34.0F, z - 23.35F, 90.0F},
               {34.0F, z - 20.05F, -90.0F},
               {34.0F, z - 16.75F, 90.0F},
               {34.0F, z - 13.45F, 90.0F},
               {34.0F, z - 10.15F, -90.0F},
               {34.0F, z - 6.85F, 90.0F}
            };
            if (this.simulation.venue(c) > 0) {
               at = new float[][]{
                  {20.5F, z + 0.2F, 0.0F}, {25.0F, z + 15.6F, 0.0F}, {28.1F, z + 15.6F, 180.0F}, {31.2F, z + 15.6F, 0.0F}, {34.3F, z + 15.6F, 180.0F}
               };
            }

            for (int k = 0; k < at.length; k++) {
               long id = seed * 71L + k * 137L;
               if (!(JourneySimulation.noise(id + 1L) > (k == 0 ? 0.62 : (k < 4 ? 0.5 : 0.55)))) {
                  float x = at[k][0] + 5.3F;
                  this.cullCenter.set(x, 1.2F, at[k][1]);
                  if (this.seen(this.cullCenter, 4.0F)) {
                     int model = Math.floorMod(id, 3);
                     this.moving
                        .add(
                           this.vehicles
                              .pose(
                                 -300000L - (c.id * 64L + k),
                                 model,
                                 PARKED_PAINT[(int)(JourneySimulation.noise(id + 5L) * PARKED_PAINT.length)],
                                 x,
                                 at[k][1],
                                 at[k][2],
                                 0.0,
                                 0.0F,
                                 0.0F,
                                 false,
                                 0.0F,
                                 false,
                                 0.0F,
                                 0.0F,
                                 0.0F,
                                 Math.abs(at[k][1] - (float)(this.simulation.position() - this.origin))
                              )
                        );
                     if (k == 0) {
                        this.segment(this.moving, true, "cylinder", "1b1d20", 23.5F, 1.5F, z + 2.3F, 24.3F, 0.65F, z + 2.15F, 0.06F);
                        this.segment(this.moving, true, "cylinder", "1b1d20", 24.3F, 0.65F, z + 2.15F, 24.740002F, 0.98F, z + 1.9F, 0.06F);
                     }
                  }
               }
            }
         }
      }
   }

   private void fareBay(float z) {
      float x = 12.75F;
      this.surfaceBox("asphalt", this.simulation.profile().roadColor, x, 0.07F, z, 2.9F, 0.12F, 17.0F);
      this.box("a6a994", 14.280001F, 0.13F, z, 0.16F, 0.26F, 17.2F);

      for (int end = -1; end <= 1; end += 2) {
         this.surfaceBox("paving", "c5c4b0", 12.900001F, 0.12F, z + end * 10.25F, 2.7F, 0.28F, 3.5F);
         this.box("a6a994", x, 0.13F, z + end * 8.5F, 2.9F, 0.26F, 0.16F);
      }

      for (float dz = -7.0F; dz <= 7.1F; dz += 2.0F) {
         this.box("e0b63a", 11.38F, 0.19F, z + dz, 0.12F, 0.025F, 1.0F);
      }

      this.box("8a9096", 14.6F, 1.4F, z + 6.5F, 0.08F, 2.8F, 0.08F);
      this.box("1f4f8f", 14.6F, 2.6F, z + 6.5F, 0.06F, 0.7F, 0.7F);
      this.box("f4f6ff", 14.56F, 2.6F, z + 6.5F, 0.02F, 0.34F, 0.34F);
   }

   private void along(float[][] p, float distance) {
      for (int i = 0; i + 1 < p.length; i++) {
         float dx = p[i + 1][0] - p[i][0];
         float dz = p[i + 1][1] - p[i][1];
         float leg = (float)Math.sqrt(dx * dx + dz * dz);
         if (distance <= leg || i + 2 == p.length) {
            float t = leg < 1.0E-4F ? 1.0F : MathUtils.clamp(distance / leg, 0.0F, 1.0F);
            this.walk[0] = p[i][0] + dx * t;
            this.walk[1] = p[i][1] + dz * t;
            this.walk[2] = (float)Math.toDegrees(Math.atan2(dx, dz));
            return;
         }

         distance -= leg;
      }
   }

   private static float length(float[][] p) {
      float sum = 0.0F;

      for (int i = 0; i + 1 < p.length; i++) {
         sum += (float)Math.hypot(p[i + 1][0] - p[i][0], p[i + 1][1] - p[i][1]);
      }

      return sum;
   }

   private boolean driverIdle(double tau) {
      float round = length(ROUND);
      double t = tau - 0.7;
      if (t < 0.0) {
         return false;
      } else if (t < round / 1.9) {
         this.along(ROUND, (float)t * 1.9F);
         this.driverMoving = true;
         return true;
      } else {
         t -= round / 1.9;
         if (t < 1.9) {
            this.walk[0] = 1.75F;
            this.walk[1] = 1.9F;
            this.walk[2] = -90.0F;
            this.driverMoving = false;
            return true;
         } else {
            t--;
            float fx = 1.75F;
            float fz = 1.9F;
            int n = IDLE.length;
            double cycle = 0.0;

            for (int k = 0; k < n; k++) {
               cycle += IDLE_HOLD[k] + Math.hypot(IDLE[(k + 1) % n][0] - IDLE[k][0], IDLE[(k + 1) % n][1] - IDLE[k][1]) / 1.35;
            }

            double first = Math.hypot(IDLE[0][0] - fx, IDLE[0][1] - fz) / 1.35;
            if (t < first) {
               float u = (float)(t / first);
               this.walk[0] = fx + (IDLE[0][0] - fx) * u;
               this.walk[1] = fz + (IDLE[0][1] - fz) * u;
               this.walk[2] = (float)Math.toDegrees(Math.atan2(IDLE[0][0] - fx, IDLE[0][1] - fz));
               this.driverMoving = true;
               return true;
            } else {
               t = (t - first) % cycle;

               for (int k = 0; k < n; k++) {
                  if (t < IDLE_HOLD[k]) {
                     this.walk[0] = IDLE[k][0];
                     this.walk[1] = IDLE[k][1];
                     this.walk[2] = IDLE_FACE[k];
                     this.driverMoving = false;
                     this.driverSpot = k;
                     return true;
                  }

                  t -= IDLE_HOLD[k];
                  float nx = IDLE[(k + 1) % n][0];
                  float nz = IDLE[(k + 1) % n][1];
                  double leg = Math.hypot(nx - IDLE[k][0], nz - IDLE[k][1]) / 1.35;
                  if (t < leg) {
                     float u = (float)(t / leg);
                     this.walk[0] = IDLE[k][0] + (nx - IDLE[k][0]) * u;
                     this.walk[1] = IDLE[k][1] + (nz - IDLE[k][1]) * u;
                     this.walk[2] = (float)Math.toDegrees(Math.atan2(nx - IDLE[k][0], nz - IDLE[k][1]));
                     this.driverMoving = true;
                     return true;
                  }

                  t -= leg;
               }

               return true;
            }
         }
      }
   }

   private void chargingDriver() {
      double tau = this.simulation.stoppedFor();
      if (!Double.isNaN(tau)) {
         double leave = this.simulation.leavingIn();
         boolean leaving = !Double.isNaN(leave);
         float cx = this.rx(this.simulation.lateral());
         float cz = (float)(this.simulation.position() - this.origin);
         this.driverSpot = -1;
         boolean plugged = tau > 0.7 + length(ROUND) / 1.9 + 1.5 && (!leaving || leave > 4.6);
         boolean shown;
         if (leaving) {
            double done = 9.5 - leave;
            shown = this.driverIdle(tau - done);
            float sx = shown ? this.walk[0] : 1.75F;
            float sz = shown ? this.walk[1] : 1.9F;
            if (done < 4.4) {
               float u = (float)(done / 4.4);
               this.walk[2] = (float)Math.toDegrees(Math.atan2(1.75F - sx, 1.9F - sz));
               this.walk[0] = sx + (1.75F - sx) * u;
               this.walk[1] = sz + (1.9F - sz) * u;
               this.driverMoving = Math.hypot(1.75F - sx, 1.9F - sz) > 0.3;
            } else if (done < 5.3) {
               this.walk[0] = 1.75F;
               this.walk[1] = 1.9F;
               this.walk[2] = -90.0F;
               this.driverMoving = false;
            } else {
               float back = length(ROUND) - (float)(done - 5.3) / 3.85F * length(ROUND);
               this.along(ROUND, Math.max(0.0F, back));
               this.walk[2] = this.walk[2] + 180.0F;
               this.driverMoving = true;
            }

            shown = leave > 0.35;
            this.driverSpot = -1;
         } else {
            shown = this.driverIdle(tau);
         }

         if (plugged) {
            this.segment(this.moving, true, "cylinder", "1b1d20", cx + 2.32F, 1.55F, cz + 2.25F, cx + 1.72F, 0.62F, cz + 2.1F, 0.06F);
            this.segment(this.moving, true, "cylinder", "1b1d20", cx + 1.72F, 0.62F, cz + 2.1F, cx + 1.1F, 0.98F, cz + 1.95F, 0.06F);
            this.put(this.moving, true, "sphere", "7fe0a0", cx + 1.1F, 1.0F, cz + 1.95F, 0.13F, 0.13F, 0.13F, 0.0F, 0.0F, true);
         }

         if (shown) {
            this.humanX = cx + this.walk[0];
            this.humanZ = cz + this.walk[1];
            this.humanBase = 0.22F;
            this.humanScale = 1.0F;
            this.aim(this.walk[2]);
            this.figure(7717L, this.simulation.profile().seed % 2L == 0L ? 26 : 9, this.driverMoving ? 1.0F : 0.0F, (float)(this.simulation.time() * 6.2), 0);
            this.visiblePeople++;
            if (!leaving && !this.driverMoving) {
               this.chatter("driver", 7717L, 19.0, 0.45);
            }

            if (!leaving && tau > 0.7 + length(ROUND) / 1.9 + 8.0) {
               this.humanPart("cylinder", "f4f1e6", 0.25F, 0.99F, 0.14F, 0.09F, 0.14F, 0.09F);
               this.humanPart("cylinder", "6b4a2f", 0.25F, 1.06F, 0.14F, 0.1F, 0.03F, 0.1F);
            }
         }
      }
   }

   private void lineUp() {
      float cx = this.rx(this.simulation.lateral());
      float cz = (float)(this.simulation.position() - this.origin);

      for (int k = 0; k < 16; k++) {
         long id = 9000L + k * 7919L + (this.avenue ? 31 : 0);
         this.humanX = cx + 1.2F + k % 8 * 1.05F;
         this.humanZ = cz - 9.5F - k / 8 * 2.3F;
         this.humanBase = 0.22F;
         this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.13F;
         this.aim(148.0F);
         this.figure(
            id,
            Math.floorMod(id, 61),
            k % 8 < 3 ? 0.0F : 1.0F,
            k * 0.9F + (float)this.simulation.time() * 0.0F,
            k % 8 == 7 ? 1 + k / 8 * 2 : (k % 8 == 6 ? 2 * (k / 8) + 2 : 0)
         );
      }
   }

   private static float ramp(double t, double from, double to) {
      return (float)Math.max(0.0, Math.min(1.0, (t - from) / (to - from)));
   }

   private static float openShut(double t, double opens, double shuts) {
      float u = ramp(t, opens, opens + 0.45) * (1.0F - ramp(t, shuts, shuts + 0.45));
      return u * u * (3.0F - 2.0F * u);
   }

   private void heroSignalsAndDoors() {
      JourneySimulation.Service service = this.simulation.service();
      boolean kerbLeft = this.rx(this.simulation.lateral() + 1.0) > this.rx(this.simulation.lateral());
      boolean in = service == JourneySimulation.Service.APPROACH || service == JourneySimulation.Service.KERB_APPROACH;
      boolean out = service == JourneySimulation.Service.DEPARTING;
      boolean both = service == JourneySimulation.Service.KERB_STOP;
      if (in || out || both) {
         boolean on = this.simulation.time() * 1.5 % 1.0 < 0.5;
         boolean left = both || in == kerbLeft;
         this.vehicles.signal(-1L, on && left, on && (both || !left));
      }

      JourneySimulation.Chunk here = this.simulation.chunkAt(this.simulation.position());
      Arrays.fill(this.doorOpen, 0.0F);
      if (this.expressway) {
         if (both) {
            double t = this.simulation.kerbDwell() - this.simulation.kerbRemaining();
            int fare = this.simulation.fare();
            boolean door = this.simulation.venueStop(this.simulation.fareStop());
            float reach = 0.5F + length(VENUE_IN) / 1.9F;
            float open = fare == 1 ? (door ? openShut(t, reach - 0.55, reach + 0.9) : openShut(t, 2.3, 3.45)) : (fare == 2 ? openShut(t, 0.55, 1.95) : 0.0F);
            this.doorOpen[kerbLeft != door ? 2 : 3] = open;
         }

         double tau = this.simulation.stoppedFor();
         if (!Double.isNaN(tau)) {
            double leave = this.simulation.leavingIn();
            float open = openShut(tau, 0.12, 1.25);
            if (!Double.isNaN(leave)) {
               open = Math.max(open, openShut(9.5 - leave, 8.5, 9.05));
            }

            this.doorOpen[kerbLeft ? 1 : 0] = open;
         }

         this.vehicles.doors(-1L, this.doorOpen);
      }
   }

   private void farePeople(float night) {
      int fare = this.simulation.fare();
      double stop = this.simulation.fareStop();
      double time = this.simulation.time();
      JourneySimulation.Service service = this.simulation.service();
      float cx = this.rx(this.simulation.lateral());
      float cz = (float)(this.simulation.position() - this.origin);
      float kerb = 14.9F;
      float roof = this.vehicles.roof(this.snapshot.carModel) + 0.13F + 0.09F;
      float back = this.snapshot.carModel == 0 ? 0.42F : 0.5F;
      double a = Math.toRadians(this.simulation.heading());
      boolean free = fare == 0 && service != JourneySimulation.Service.REFUELLING;
      this.put(
         this.moving,
         true,
         "box",
         free ? "ffd15a" : "8a7a4a",
         cx - (float)Math.sin(a) * back,
         roof,
         cz - (float)Math.cos(a) * back,
         0.54F,
         0.17F,
         0.22F,
         (float)this.simulation.heading(),
         0.0F,
         free
      );
      long id = this.simulation.fareCount() * 7919L + 11L;
      int style = Math.floorMod(id, 61);
      boolean door = fare != 0 && this.simulation.venueStop(stop);
      if (fare == 1 && door) {
         float sx = this.rx(15.5);
         float sz = (float)(stop - this.origin);
         float reach = 0.5F + length(VENUE_IN) / 1.9F;
         double t = service == JourneySimulation.Service.KERB_STOP ? this.simulation.kerbDwell() - this.simulation.kerbRemaining() : -1.0;
         if (t < reach) {
            boolean going = t > 0.5;
            this.along(VENUE_IN, going ? (float)(t - 0.5) * 1.9F : 0.0F);
            float px = sx + this.walk[0];
            float pz = sz + this.walk[1];
            this.cullCenter.set(px, 1.0F, pz);
            if (this.seen(this.cullCenter, 2.5F)) {
               this.humanX = px;
               this.humanZ = pz;
               this.humanBase = 0.24F;
               this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.12F;
               this.aim(going ? this.walk[2] : -120.0F);
               this.figure(id, style, going ? 1.0F : 0.0F, (float)(time * 7.6), !going && time * 0.7 % 1.0 < 0.5 ? 4 : 0);
               this.visiblePeople++;
               if (!going && time * 0.7 % 1.0 < 0.5) {
                  this.overlays
                     .say(this.camera, "hail", Math.floorMod(id, 97), px, this.humanBase + 1.84F * this.humanScale, pz, (float)(time * 0.7 % 1.0 / 0.7), 0.714F);
               }
            }
         } else {
            this.overlays.say(this.camera, "where", Math.floorMod(id, 97), cx - 1.5F, 2.2F, cz - 0.7F, (float)(t - reach - 0.2), 2.4F);
         }
      }

      if (fare == 1 && !door && !Double.isNaN(stop)) {
         float z = (float)(stop - this.origin) + 1.4F;
         double t = service == JourneySimulation.Service.KERB_STOP ? 6.5 - this.simulation.kerbRemaining() : -1.0;
         if (t < 3.3) {
            float u = t < 0.9 ? 0.0F : (float)((t - 0.9) / 2.4);
            u = u * u * (3.0F - 2.0F * u);
            float px = kerb + (cx + 1.33F - kerb) * u;
            float pz = z + (cz - 0.7F - z) * u;
            this.cullCenter.set(px, 1.0F, pz);
            if (this.seen(this.cullCenter, 2.5F)) {
               this.humanX = px;
               this.humanZ = pz;
               this.humanBase = u > 0.45F ? 0.14F : 0.27F;
               this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.12F;
               this.aim(u > 0.0F && u < 1.0F ? (float)Math.toDegrees(Math.atan2(cx + 1.33F - kerb, cz - 0.7F - z)) : -90.0F);
               this.figure(id, style, u > 0.0F && u < 1.0F ? 1.0F : 0.0F, (float)(time * 6.4), u == 0.0F && time * 0.7 % 1.0 < 0.5 ? 4 : 0);
               this.visiblePeople++;
               if (u == 0.0F && time * 0.7 % 1.0 < 0.5) {
                  this.overlays
                     .say(this.camera, "hail", Math.floorMod(id, 97), px, this.humanBase + 1.84F * this.humanScale, pz, (float)(time * 0.7 % 1.0 / 0.7), 0.714F);
               }
            }
         }
      }

      if (fare == 1 && !door && service == JourneySimulation.Service.KERB_STOP) {
         double told = 6.5 - this.simulation.kerbRemaining() - 2.6;
         this.overlays.say(this.camera, "where", Math.floorMod(id, 97), cx + 1.5F, 2.2F, cz - 0.7F, (float)told, 2.4F);
      }

      if (fare == 2 && service == JourneySimulation.Service.KERB_STOP) {
         double t = this.simulation.kerbDwell() - this.simulation.kerbRemaining();
         if (t > 1.3) {
            this.setDownId = id;
            this.setDownStart = time - (t - 1.3);
            this.setDownZ = this.simulation.position();
            this.setDownDoor = door;
         }
      }

      double gone = time - this.setDownStart;
      if (gone >= 0.0 && gone < 16.0) {
         float z0 = (float)(this.setDownZ - this.origin);
         float car = this.rx(7.6);
         float pace = this.setDownDoor ? 1.9F : 1.35F;
         float[][] path = new float[][]{{car + 1.33F, z0 - 0.7F}, {kerb + 0.2F, z0 + 0.6F}, {kerb + 0.2F, z0 + 6.5F}, {kerb + 4.2F, z0 + 8.5F}};
         if (this.setDownDoor) {
            float fx = this.rx(15.5);
            path = new float[VENUE_OUT.length][2];

            for (int k = 0; k < path.length; k++) {
               path[k][0] = fx + VENUE_OUT[k][0];
               path[k][1] = z0 + VENUE_OUT[k][1];
            }
         }

         this.along(path, (float)gone * pace);
         if (gone * pace < length(path)) {
            this.cullCenter.set(this.walk[0], 1.0F, this.walk[1]);
            if (this.seen(this.cullCenter, 2.5F)) {
               this.humanX = this.walk[0];
               this.humanZ = this.walk[1];
               this.humanBase = this.setDownDoor ? 0.24F : (this.walk[0] < 14.3F ? 0.14F : 0.27F);
               this.humanScale = 0.94F + (float)JourneySimulation.noise(this.setDownId * 23L + 7L) * 0.12F;
               this.aim(this.walk[2]);
               this.figure(this.setDownId, Math.floorMod(this.setDownId, 61), 1.0F, (float)(time * (this.setDownDoor ? 7.6 : 6.4)), 0);
               this.visiblePeople++;
               this.overlays
                  .say(
                     this.camera,
                     "thanks",
                     Math.floorMod(this.setDownId, 97),
                     this.walk[0],
                     this.humanBase + 1.84F * this.humanScale,
                     this.walk[1],
                     (float)gone - 0.2F,
                     2.6F
                  );
            }
         }
      }
   }

   private void curb(float x, float z, float length) {
      this.box("b9baa9", x, 0.22F, z, 0.22F, 0.39F, length);

      for (float zz = z - length * 0.5F + 2.0F; zz < z + length * 0.5F; zz += 4.0F) {
         this.box("949e93", x, 0.42F, zz, 0.225F, 0.012F, 0.045F);
      }
   }

   private void roadDrain(float x, float z) {
      this.box("4e5c58", x, 0.178F, z, 0.48F, 0.025F, 0.9F);

      for (int k = 0; k < 4; k++) {
         this.box("8e978a", x, 0.196F, z + (k - 1.5F) * 0.19F, 0.43F, 0.018F, 0.06F);
      }
   }

   private boolean roadsideSlotClear(JourneySimulation.Chunk c, int side, float z, float length) {
      float event = side < 0 ? this.eventZ(c) : Float.NaN;
      if (!Float.isNaN(event) && Math.abs(z - event) < 18.5F) {
         return false;
      }
      if (side < 0 && ((this.fork(c) && z > 66.0F) || (this.forkBefore(c) && z < 132.0F))) {
         return false;
      }
      if (side < 0 && this.stadium(c) && Math.abs(z - this.stadiumZ(c)) < 62.0F) {
         return false;
      }
      double wz = c.start + z;
      if (c.terrain == JourneySimulation.Terrain.TOWN && (this.mainJunctionAt(c, wz) || Math.abs(wz - (c.stopLine() + 10.0)) <= 20.0)) {
         return false;
      }
      if (side > 0 && this.forecourtAt(wz, 31.0) || side < 0 && this.airfield(c)) {
         return false;
      }
      if (side < 0 && this.expressway && Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) == 4 && z > length - 62.0F) {
         return false;
      }
      if (c.terrain == JourneySimulation.Terrain.BRIDGE && (this.expressway || z > 13.0F && z < 96.0F)) {
         return false;
      }
      if (this.expressway && this.gapAt(c, z, this.avenue ? 12.0F : 22.0F, side)) {
         return false;
      }
      if (this.tollPlaza(c) && Math.abs(z - 36.0F) < 17.0F) {
         return false;
      }
      return this.expressway || c.terrain != JourneySimulation.Terrain.TUNNEL || !(z > 15.0F && z < 101.0F);
   }

   private void roadsideBuildings(JourneySimulation.Chunk c, float length) {
      int bins = Math.max(1, (int)Math.ceil(length / 18.0F));
      boolean[][] osmUsed = new boolean[2][bins];
      if (this.corridor != null && this.kit != null && c.terrain != JourneySimulation.Terrain.BRIDGE) {
         float bayZ = this.fareBayZ(c);
         for (MapCorridor.Building b : this.corridor.buildingsIn(c.start, c.end())) {
            float z = (float)(b.s - c.start);
            if (z < 6.0F || z > length - 6.0F || !this.roadsideSlotClear(c, b.side, z, length)) {
               continue;
            }
            if (b.side > 0 && this.expressway && !this.avenue && !Float.isNaN(bayZ) && z > bayZ - 42.0F && z < bayZ + 14.0F) {
               continue;
            }
            long bSeed = c.seed + Math.round(b.s) * 37L + b.side * 79L;
            this.cityBlock(b.side * b.offset, z, b.w, b.d, b.floors, bSeed, b.side > 0 ? 90.0F : -90.0F, b.shops);
            int sideIdx = b.side < 0 ? 0 : 1;
            int minBin = Math.max(0, (int)Math.floor((z - b.w * 0.5F) / 18.0F));
            int maxBin = Math.min(bins - 1, (int)Math.floor((z + b.w * 0.5F) / 18.0F));
            for (int bin = minBin; bin <= maxBin; bin++) {
               osmUsed[sideIdx][bin] = true;
            }
         }
      }

      for (int side : new int[]{-1, 1}) {
         int sideIdx = side < 0 ? 0 : 1;
         for (int j = 0; j < length / 18.0F; j++) {
            float z = j * 18 + 9;
            double wz = c.start + z;
            float event = side < 0 ? this.eventZ(c) : Float.NaN;
            if (!Float.isNaN(event) && Math.abs(z - event) < 18.5F) {
               if (z < event) {
                  this.eventGround(c, event);
               }
            } else if (this.roadsideSlotClear(c, side, z, length)) {
               double urban = this.urbanAt(wz);
               if (!(urban < 0.16)) {
                  long seed = c.seed + j * 237L + side * 79L;
                  float bayZ = this.fareBayZ(c);
                  if (side > 0 && this.expressway && !this.avenue && !Float.isNaN(bayZ) && z > bayZ - 42.0F && z < bayZ + 14.0F) {
                     this.surfaceBox("paving", "b9b39c", 16.2F, 0.08F, z, 14.4F, 0.15F, 18.0F);
                     this.box("a59f8c", 23.5F, 0.55F, z, 0.3F, 1.0F, 18.0F);
                     if (j % 2 == 0) {
                        this.bench(12.5F, z - 3.0F, 0.0F);
                        this.planter(20.5F, z + 4.0F, seed);
                     } else {
                        this.shrub(21.5F, z - 5.0F, 0.8F, seed);
                        this.shrub(21.8F, z + 2.0F, 0.7F, seed + 3L);
                        this.box("7a5a3a", 13.2F, 0.45F, z + 5.0F, 1.2F, 0.6F, 1.2F);
                        this.box("8a6a44", 13.3F, 1.0F, z + 5.1F, 1.0F, 0.5F, 1.0F);
                     }
                  } else if (j < bins && osmUsed[sideIdx][j]) {
                     this.surfaceBox("paving", "b9b39c", side * 12.6F, 0.08F, z, 6.2F, 0.15F, 18.0F);
                     if (j % 2 == 1) {
                        this.roadDrain(side * 5.83F, z - 3.0F);
                     }
                  } else if (this.cityFrontage(c, side, z, urban, seed)) {
                     if (j % 2 == 1) {
                        if (!this.expressway) {
                           this.lamp(side * 7.95F, z + 4.0F);
                        }

                        this.roadDrain(side * 5.83F, z - 3.0F);
                     }
                  } else {
                     float row = 16.8F + (float)(1.0 - urban) * 11.0F;
                     if (JourneySimulation.noise(seed + 91L) < urban * 0.91) {
                        float w = 6.3F + (float)JourneySimulation.noise(seed + 21L) * 3.2F;
                        float d = 6.7F + (float)JourneySimulation.noise(seed + 34L) * 2.4F;
                        float h = 3.7F + (float)(urban * JourneySimulation.noise(seed + 57L) * 4.0);
                        this.houseFacing(side * row, z, w, h, d, (int)(seed % 731L), side > 0 ? 90.0F : -90.0F);
                        float pathEnd = row - d * 0.5F;
                        this.surfaceBox("paving", "bcbca5", side * ((9.0F + pathEnd) * 0.5F), 0.07F, z, Math.max(0.5F, pathEnd - 9.0F), 0.12F, 1.6F);
                        if (urban < 0.65) {
                           for (int k = -1; k <= 1; k++) {
                              this.shrub(side * (pathEnd + 0.5F), z + k * 3.2F, 0.75F, seed + k * 19);
                           }

                           this.box("a5a790", side * (row + 1.0F), 0.5F, z + w * 0.7F, 10.0F, 0.9F, 0.18F);
                        }
                     } else if (urban > 0.65) {
                        this.surfaceBox("paving", "b5b9a3", side * 14, 0.08F, z, 8.0F, 0.15F, 12.0F);
                        this.bench(side * 12, z - 2.0F, 0.0F);
                        this.planter(side * 17, z + 3.0F, seed);
                        this.tree(side * 17, z - 3.0F, 0.86F, false, seed + 17L);
                     }

                     if (j % 2 == 0) {
                        this.tree(side * 10.6F, z + 5.0F, 0.67F + (float)JourneySimulation.noise(seed) * 0.25F, false, seed + 37L);
                        this.surfaceBox("grass", "6b805d", side * 10.6F, 0.01F, z + 5.0F, 2.8F, 0.1F, 2.8F);
                     }

                     if (j % 2 == 1 && urban > 0.5) {
                        this.lamp(side * 7.95F, z + 4.0F);
                        this.roadDrain(side * 5.83F, z - 3.0F);
                     }
                  }
               }
            }
         }
      }
   }

   private void townJunction(JourneySimulation.Chunk c, float length) {
      float line = (float)(c.stopLine() - c.start);
      float intersection = line + 10.0F;

      for (int side : new int[]{-1, 1}) {
         this.surfaceBox("paving", "c5c4b0", side * 7.6F, 0.12F, (intersection - 6.0F) * 0.5F, 2.7F, 0.28F, intersection - 6.0F);
         if (side < 0 && this.fork(c)) {
            float open = 80.0F;
            float shut = Math.min(length, this.forkClear(c));
            this.surfaceBox("paving", "c5c4b0", side * 7.6F, 0.12F, (intersection + 6.0F + open) * 0.5F, 2.7F, 0.28F, open - intersection - 6.0F);
            this.curb(side * 6.18F, (intersection + 6.0F + open) * 0.5F, open - intersection - 6.0F);
            if (length - shut > 2.0F) {
               this.surfaceBox("paving", "c5c4b0", side * 7.6F, 0.12F, (shut + length) * 0.5F, 2.7F, 0.28F, length - shut);
            }
         } else {
            this.surfaceBox("paving", "c5c4b0", side * 7.6F, 0.12F, (intersection + 6.0F + length) * 0.5F, 2.7F, 0.28F, length - intersection - 6.0F);
            this.curb(side * 6.18F, (intersection + 6.0F + length) * 0.5F, length - intersection - 6.0F);
         }

         this.curb(side * 6.18F, (intersection - 6.0F) * 0.5F, intersection - 6.0F);
         this.box("a5ac96", side * 183, -0.015F, intersection, 354.0F, 0.15F, 14.0F);
         this.surfaceBox("asphalt", this.simulation.profile().roadColor, side * 183, 0.07F, intersection, 354.0F, 0.12F, 12.0F);
         this.box("dedcc4", side * 183, 0.19F, intersection - 5.65F, 354.0F, 0.025F, 0.12F);
         this.box("dedcc4", side * 183, 0.19F, intersection + 5.65F, 354.0F, 0.025F, 0.12F);

         for (int j = 3; j < 60; j++) {
            this.box("dedcc4", side * j * 6, 0.19F, intersection, 2.8F, 0.025F, 0.13F);
         }

         this.box("dedcc4", side * 9, 0.19F, intersection - side * 2.9F, 0.28F, 0.025F, 5.6F);

         for (int bank : new int[]{-1, 1}) {
            this.surfaceBox("paving", "c5c4b0", side * 37, 0.12F, intersection + bank * 7.6F, 62.0F, 0.28F, 2.7F);

            for (int j = 0; j < 4; j++) {
               float x = side * (26 + j * 15);
               if (bank >= 0 || j != 0) {
                  if (this.kit != null) {
                     if (!this.avenue || side <= 0 || this.district(c) != 2) {
                        long s = c.seed + j * 311L + bank * 53L + side * 17L;
                        float d = 8.5F + (float)JourneySimulation.noise(s + 1L) * 3.0F;
                        this.cityBlock(
                           side * ((this.expressway && side > 0 ? 36 : 31) + j * 15),
                           intersection + bank * (10.3F + d * 0.5F),
                           13.6F,
                           d,
                           side > 0 ? 1 + (int)(JourneySimulation.noise(s + 2L) * 2.0) : (this.avenue ? 4 : 2) + (int)(JourneySimulation.noise(s + 2L) * 3.4),
                           s,
                           bank > 0 ? 0.0F : 180.0F,
                           true
                        );
                     }
                  } else {
                     this.house(x, intersection + bank * 17, 7.3F, 4.2F + j % 2 * 2.4F, 7.8F, c.id * 13 + j + bank * 7);
                     if (j % 2 == 0) {
                        this.tree(x + side * 5, intersection + bank * 11, 0.72F, false, c.seed + j * 31 + bank);
                     }
                  }
               }
            }
         }
      }

      if (!this.expressway) {
         this.box("dedcc4", 3.0F, 0.19F, line, 5.6F, 0.025F, 0.28F);
         this.box("dedcc4", -3.0F, 0.19F, intersection + 10.0F, 5.6F, 0.025F, 0.28F);

         for (int jx = -5; jx <= 5; jx++) {
            this.box("dedcc4", jx * 1.05F, 0.19F, line + 3.0F, 0.6F, 0.025F, 1.1F);
            this.box("dedcc4", jx * 1.05F, 0.19F, intersection + 7.0F, 0.6F, 0.025F, 1.1F);
         }

         for (int side : new int[]{-1, 1}) {
            this.surfaceBox("paving", "cebd83", side * 6.8F, 0.278F, line + 3.0F, 0.9F, 0.025F, 1.4F);
            this.box("405a54", side * 7.0F, 1.5F, line + 4.4F, 0.1F, 3.0F, 0.1F);
            this.box("344d49", side * 7.0F, 2.7F, line + 4.4F, 0.34F, 0.55F, 0.25F);
         }
      }
   }

   private float riverCenter(JourneySimulation.Chunk c, double worldZ) {
      double distance = 100.0;
      if (c.id == 0 || this.simulation.chunkAt(c.start - 0.01).region != JourneyDirector.Region.RIVERSIDE) {
         distance = Math.min(distance, worldZ - c.start);
      }

      if (this.simulation.chunkAt(c.end() + 0.01).region != JourneyDirector.Region.RIVERSIDE) {
         distance = Math.min(distance, c.end() - worldZ);
      }

      double blend = Math.max(0.0, Math.min(1.0, distance / 90.0));
      blend = blend * blend * (3.0 - 2.0 * blend);
      return (float)(-28.0 - 3.2 * Math.sin(worldZ * 0.017) - 0.9 * Math.sin(worldZ * 0.005) - (1.0 - blend) * 110.0);
   }

   private float riverWidth(double worldZ) {
      return 17.5F + (float)Math.sin(worldZ * 0.011) * 1.5F;
   }

   private boolean clearOfRiver(JourneySimulation.Chunk c, float x, float z) {
      return c.region != JourneyDirector.Region.RIVERSIDE || Math.abs(x - this.riverCenter(c, c.start + z)) > this.riverWidth(c.start + z) * 0.5F + 2.5F;
   }

   private void riverside(JourneySimulation.Chunk c, float length) {
      this.riverRibbon(c, length, true);
      this.riverRibbon(c, length, false);

      for (float z = 0.0F; z < length; z += 8.0F) {
         float span = Math.min(8.0F, length - z);
         float a = this.riverCenter(c, c.start + z);
         float b = this.riverCenter(c, c.start + z + span);
         float x = (a + b) * 0.5F;
         float mid = z + span * 0.5F;
         float width = this.riverWidth(c.start + mid);
         if (z % 24.0F == 0.0F && x > -70.0F) {
            this.shrub(x + width * 0.5F + 2.2F, mid, 0.65F, c.seed + (long)z * 23L);
            this.put(this.world, false, "sphere", "9a9c88", x - width * 0.5F - 1.9F, 0.25F, mid + 1.0F, 1.5F, 0.8F, 1.1F, 17.0F, 0.0F, false);
         }
      }
   }

   private void riverRibbon(JourneySimulation.Chunk c, float length, boolean bank) {
      MeshBuilder geometry = new MeshBuilder();
      geometry.begin(9L, 4);
      float y = bank ? -0.015F : 0.0125F;

      for (float z = 0.0F; z < length; z += 8.0F) {
         float end = Math.min(length, z + 8.0F);
         float a = this.riverCenter(c, c.start + z);
         float b = this.riverCenter(c, c.start + end);
         float aw = this.riverWidth(c.start + z) * 0.5F + (bank ? 1.5F : 0.0F);
         float bw = this.riverWidth(c.start + end) * 0.5F + (bank ? 1.5F : 0.0F);
         geometry.rect(a - aw, y, z, b - bw, y, end, b + bw, y, end, a + aw, y, z, 0.0F, 1.0F, 0.0F);
      }

      Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, geometry.getNumVertices(), geometry.getNumIndices(), geometry.getAttributes());
      geometry.end(mesh);
      Material material = (Material)this.model(bank ? "grass" : "water", bank ? "a5a889" : "6d9496", false).materials.first();
      this.builder.begin();
      this.builder.part("river", mesh, 4, material);
      Model strip = this.builder.end();
      this.buildingModels.add(strip);
      this.world.add(new ModelInstance(strip));
   }

   private void ruralScenery(JourneySimulation.Chunk c, float length) {
      if (!this.expressway) {
         for (int side : new int[]{-1, 1}) {
            for (int j = 0; j < length / 14.0F; j++) {
               float z = j * 14 + 7;
               double wz = c.start + z;
               if ((side <= 0 || !this.forecourtAt(wz, 28.0))
                  && (c.terrain != JourneySimulation.Terrain.BRIDGE || !(z > 16.0F) || !(z < 92.0F))
                  && (c.terrain != JourneySimulation.Terrain.TUNNEL || side >= 0 || !(z > 18.0F) || !(z < 100.0F))) {
                  double urban = this.simulation.settlementAt(wz);
                  double woods = this.simulation.woodlandAt(wz);
                  long seed = c.seed + j * 31L + side * 71;
                  if (!(urban > 0.65)) {
                     if (JourneySimulation.noise(seed + 7L) < 0.52 + woods * 0.45) {
                        float x = side * (13.6F + (float)JourneySimulation.noise(seed + 11L) * 12.0F);
                        if (this.clearOfRiver(c, x, z)) {
                           this.tree(
                              x,
                              z,
                              0.78F + (float)JourneySimulation.noise(seed + 29L) * 0.57F,
                              c.region == JourneyDirector.Region.HILLS || c.region == JourneyDirector.Region.WOODLAND && j % 3 == 0,
                              seed
                           );
                        }
                     }

                     if (woods > 0.42) {
                        float farX = side * (35.0F + (float)JourneySimulation.noise(seed + 41L) * 18.0F);
                        if (this.clearOfRiver(c, farX, z + 4.0F)) {
                           this.tree(farX, z + 4.0F, 1.3F + (float)JourneySimulation.noise(seed + 61L) * 0.7F, j % 3 == 0, seed + 93L);
                        }

                        if (JourneySimulation.noise(seed + 159L) < (woods - 0.42) * 1.6) {
                           float x = side * (23.0F + (float)JourneySimulation.noise(seed + 181L) * 7.0F);
                           float zz = Math.min(length - 0.2F, z + 6.0F);
                           if (this.clearOfRiver(c, x, zz)) {
                              this.tree(x, zz, 1.03F + (float)JourneySimulation.noise(seed + 211L) * 0.58F, j % 4 == 0, seed + 227L);
                           }
                        }

                        if (j % 2 == 0) {
                           this.shrub(side * 11.5F, z, 0.7F + (float)woods * 0.5F, seed + 137L);
                        }
                     }

                     if (urban < 0.3
                        && c.terrain == JourneySimulation.Terrain.COUNTRY
                        && c.region != JourneyDirector.Region.HILLS
                        && c.region != JourneyDirector.Region.WOODLAND) {
                        this.box("92886c", side * 10.2F, 0.61F, z, 0.13F, 1.25F, 0.13F);
                        this.box("b7ad90", side * 10.2F, 0.78F, z + 5.8F, 0.1F, 0.11F, 11.6F);
                        this.box("a99e83", side * 10.2F, 0.36F, z + 5.8F, 0.09F, 0.09F, 11.6F);
                     }
                  }
               }
            }
         }

         if (c.region == JourneyDirector.Region.COUNTRY || c.region == JourneyDirector.Region.SUBURB) {
            this.surfaceBox("grass", "b1aa73", -41.0F, -0.01F, length * 0.38F, 46.0F, 0.075F, length * 0.63F);
            this.surfaceBox("grass", "8a9b71", 45.0F, -0.01F, length * 0.7F, 43.0F, 0.075F, length * 0.46F);

            for (int k = 0; k < 6; k++) {
               this.shrub(-18.0F, 12.0F + k * length * 0.14F, 0.9F, c.seed + k * 13);
            }

            if (c.region == JourneyDirector.Region.COUNTRY) {
               this.house(-48.0F, length * 0.33F, 11.0F, 5.1F, 15.0F, c.id + 71);

               for (int k = 0; k < 3; k++) {
                  this.put(this.world, false, "cylinder", "bbab78", -29 - k * 6, 0.9F, length * 0.61F + k * 4, 1.8F, 2.3F, 1.8F, 0.0F, 90.0F, false);
               }
            }
         }

         if (c.region == JourneyDirector.Region.RIVERSIDE) {
            this.riverside(c, length);
         }

         if (c.region == JourneyDirector.Region.HILLS || c.region == JourneyDirector.Region.WOODLAND || c.terrain == JourneySimulation.Terrain.TUNNEL) {
            for (int side : new int[]{-1, 1}) {
               for (int jx = 0; jx < 4; jx++) {
                  float z = 20.0F + jx * length / 4.0F;
                  float height = (c.region == JourneyDirector.Region.HILLS ? 24 : 12) + (float)JourneySimulation.noise(c.seed + jx * 31) * 17.0F;
                  this.put(
                     this.world, false, "sphere", side < 0 ? "718467" : "7c8e70", side * (55 + jx * 11), -4.0F, z, 58.0F, height, 72.0F, 0.0F, 0.0F, false
                  );
                  if (c.region == JourneyDirector.Region.HILLS && jx % 2 == 0) {
                     this.put(this.world, false, "sphere", "8d9282", side * 43, 1.0F, z + 12.0F, 11.0F, 10.0F, 15.0F, 18.0F, 0.0F, false);
                  }
               }
            }
         }
      }
   }

   private void buildChunk(JourneySimulation.Chunk c) {
      long began = System.nanoTime();
      this.world.clear();
      this.buildingTrees.clear();
      this.buildingLampPools.clear();
      this.buildingMediaBoards.clear();
      float length = (float)c.length;
      float start = c.id == 0 ? -320.0F : 0.0F;
      float end = length;
      float middle = (start + length) * 0.5F;
      boolean lagoon = this.expressway && c.terrain == JourneySimulation.Terrain.BRIDGE;
      if (!lagoon) {
         if (c.terrain == JourneySimulation.Terrain.BRIDGE) {
            this.surfaceBox("grass", this.simulation.profile().grassColor, 0.0F, -0.6F, (start + 24.0F) * 0.5F, 900.0F, 1.1F, 24.0F - start);
            this.surfaceBox("grass", this.simulation.profile().grassColor, 0.0F, -0.6F, (84.0F + length) * 0.5F, 900.0F, 1.1F, length - 84.0F);
            this.box("85907a", 0.0F, -3.2F, 54.0F, 900.0F, 1.0F, 60.0F);
            this.box("b7b18f", 0.0F, -0.35F, 24.0F, 900.0F, 0.5F, 3.0F);
            this.box("b7b18f", 0.0F, -0.35F, 84.0F, 900.0F, 0.5F, 3.0F);
         } else {
            this.surfaceBox("grass", this.simulation.profile().grassColor, 0.0F, -0.6F, middle, 900.0F, 1.1F, length - start);
         }
      }

      float roadWidth = this.expressway ? 22.6F : 12.0F;
      if (!lagoon) {
         this.box("a6a994", 0.0F, -0.015F, middle, roadWidth + 2.0F, 0.15F, length - start);
      }

      this.surfaceBox("asphalt", this.simulation.profile().roadColor, 0.0F, 0.07F, middle, roadWidth, 0.12F, length - start);
      if (c.terrain == JourneySimulation.Terrain.BRIDGE && !this.expressway) {
         this.bridge(0.0F);
      }

      if (c.terrain == JourneySimulation.Terrain.TUNNEL && !this.expressway) {
         this.tunnel(0.0F);
      }

      if (c.terrain == JourneySimulation.Terrain.TOWN) {
         this.townJunction(c, length);
      } else if (c.terrain == JourneySimulation.Terrain.COUNTRY) {
         for (float z = 0.0F; z < length; z += 12.0F) {
            float span = Math.min(12.0F, length - z);
            double density = this.urbanAt(c.start + z + span * 0.5F);
            if (density > 0.2) {
               float width = (float)Math.min(2.7, (density - 0.2) * 11.0);

               for (int side : new int[]{-1, 1}) {
                  if (side < 0 || !this.forecourtAt(c.start + z + span * 0.5F, 25.0) && (!this.expressway || !this.nearFareBay(c, z + span * 0.5F, 13.0F))) {
                     this.surfaceBox("paving", "c5c4b0", side * (6.3F + width * 0.5F), 0.12F, z + span * 0.5F, width, 0.28F, span);
                  }
               }
            }
         }
      }

      this.roadsideBuildings(c, length);
      this.ruralScenery(c, length);
      int first = (int)Math.ceil((c.start + start) / 6.0);
      if (!this.expressway) {
         for (int j = first; j * 6 < c.end(); j++) {
            if (!this.mainJunctionAt(c, j * 6)) {
               this.box("dedcc4", 0.0F, 0.19F, (float)(j * 6 - c.start), 0.13F, 0.025F, 2.8F);
            }
         }
      }

      if (!this.expressway) {
         if (c.terrain == JourneySimulation.Terrain.TOWN) {
            float center = (float)(c.stopLine() + 10.0 - c.start);
            float a = center - 6.0F;
            float b = center + 6.0F;

            for (int sidex : new int[]{-1, 1}) {
               this.box("dedcc4", sidex * 5.65F, 0.19F, (start + a) * 0.5F, 0.11F, 0.025F, a - start);
               this.box("dedcc4", sidex * 5.65F, 0.19F, (b + end) * 0.5F, 0.11F, 0.025F, end - b);
            }
         } else {
            for (int sidex : new int[]{-1, 1}) {
               this.box("dedcc4", sidex * 5.65F, 0.19F, middle, 0.11F, 0.025F, end - start);
            }
         }
      }

      for (JourneySimulation.Station station : this.nearbyStations) {
         if (station.chunkId == c.id) {
            if (this.expressway) {
               this.forecourt((float)(station.position - c.start), c.seed + station.id * 31L, this.simulation.venue(c));
            } else {
               this.station((float)(station.position - c.start));
            }
         }
      }

      if (this.expressway) {
         this.shiftRoadside();
         this.expresswayChunk(c, start, end);
         int mark = this.world.size;
         this.marketExtras(c);

         for (int i = mark; i < this.world.size; i++) {
            this.marketItems.add((ModelInstance)this.world.get(i));
         }

         this.world.truncate(mark);
         this.festiveExtras(c, start, end);

         for (int i = mark; i < this.world.size; i++) {
            this.festiveItems.add((ModelInstance)this.world.get(i));
         }

         this.world.truncate(mark);
      }

      this.tiles.put(c.id, new JourneyApplication.WorldTile(c));
      this.cacheBuilds++;
      this.world.clear();
      float took = (float)(System.nanoTime() - began) / 1000000.0F;
      if (this.cacheBuilds > 3 && took > this.slowestBuild) {
         this.slowestBuild = took;
         this.slowestLap = this.expressway ? Math.floorMod(c.id, JourneySimulation.EXPRESSWAY_LAP) : -1;
      }

      this.buildingTrees.clear();
      this.marketItems.clear();
      this.festiveItems.clear();

      for (Model model : this.buildingModels) {
         model.dispose();
      }

      this.buildingModels.clear();
   }

   private void updateWorld() {
      double nextOrigin = Math.floor(this.simulation.position() / 512.0) * 512.0;
      if (nextOrigin != this.origin) {
         float delta = (float)(nextOrigin - this.origin);
         if (!this.firstCamera) {
            this.camera.position.z -= delta;
            this.focus.z -= delta;
            if (this.cut > 0.0F) {
               this.cutPoint.z -= delta;
            }
         }

         this.origin = nextOrigin;
      }

      this.nearbyStations = this.simulation.stationsNear(600.0, 800.0);

      for (JourneySimulation.Chunk chunk : this.simulation.chunksNear(300.0, 500.0)) {
         if (!this.tiles.containsKey(chunk.id)) {
            this.buildChunk(chunk);
            if (!this.firstCamera) {
               break;
            }
         }
      }

      Iterator<JourneyApplication.WorldTile> iterator = this.tiles.values().iterator();

      while (iterator.hasNext()) {
         JourneyApplication.WorldTile tile = iterator.next();
         if (tile.chunk.end() < this.simulation.position() - 380.0 || tile.chunk.start > this.simulation.position() + 800.0) {
            tile.dispose();
            iterator.remove();
         }
      }

      this.maxTiles = Math.max(this.maxTiles, this.tiles.size());
   }

   private void light(JourneySimulation.Chunk c, float x) {
      float line = (float)(c.stopLine() - this.origin);
      JourneySimulation.Phase phase = this.simulation.phase(c);
      if (this.avenue) {
         float side = x >= 0.0F ? 1.0F : -1.0F;
         this.put(this.moving, true, "box", "6a7278", x, 3.7F, line, 0.2F, 7.4F, 0.2F, 0.0F, 0.0F, false);
         this.put(this.moving, true, "box", "6a7278", x - side * 3.1F, 7.05F, line, 6.2F, 0.18F, 0.18F, 0.0F, 0.0F, false);
         this.put(this.moving, true, "box", "1b5e3a", x - side * 2.6F, 7.36F, line, 2.3F, 0.44F, 0.08F, 0.0F, 0.0F, false);
         this.put(this.moving, true, "box", "f0efe6", x - side * 2.6F, 7.36F, line, 1.9F, 0.14F, 0.1F, 0.0F, 0.0F, false);
         float faceZ = line + (side > 0.0F ? -0.24F : 0.24F);

         for (float offset : new float[]{2.4F, 5.8F}) {
            float hx = x - side * offset;
            this.put(this.moving, true, "box", "e8b824", hx, 6.15F, line, 0.56F, 1.68F, 0.44F, 0.0F, 0.0F, false);
            this.put(this.moving, true, "box", "24272a", hx, 6.15F, line, 0.62F, 1.74F, 0.12F, 0.0F, 0.0F, false);

            for (int k = 0; k < 3; k++) {
               String col = k == 0
                  ? (phase == JourneySimulation.Phase.RED ? "f07b57" : "604c45")
                  : (k == 1 ? (phase == JourneySimulation.Phase.AMBER ? "f4cf72" : "686049") : (phase == JourneySimulation.Phase.GREEN ? "a4d7a3" : "42635b"));
               this.put(this.moving, true, "sphere", col, hx, 6.69F - k * 0.54F, faceZ, 0.36F, 0.36F, 0.12F, 0.0F, 0.0F, true);
            }
         }
      } else {
         this.put(this.moving, true, "box", "47665f", x, 3.5F, line, 0.16F, 7.0F, 0.16F, 0.0F, 0.0F, false);
         this.put(this.moving, true, "box", "29464b", x, 6.0F, line, 0.66F, 1.95F, 0.5F, 0.0F, 0.0F, false);

         for (int k = 0; k < 3; k++) {
            String col = k == 0
               ? (phase == JourneySimulation.Phase.RED ? "f07b57" : "604c45")
               : (k == 1 ? (phase == JourneySimulation.Phase.AMBER ? "f4cf72" : "686049") : (phase == JourneySimulation.Phase.GREEN ? "a4d7a3" : "42635b"));
            this.put(this.moving, true, "sphere", col, x, 6.6F - k * 0.59F, line - 0.28F, 0.39F, 0.39F, 0.12F, 0.0F, 0.0F, true);
         }
      }
   }

   private void hose() {
      if (this.simulation.service() == JourneySimulation.Service.REFUELLING && this.simulation.battery() < 100) {
         float z = (float)(this.simulation.position() - this.origin);
         float o = this.expressway ? 5.3F : 0.0F;
         Vector3[] p = new Vector3[]{
            new Vector3(17.7F + o, 1.6F, z + 4.0F),
            new Vector3(17.2F + o, 0.65F, z + 3.4F),
            new Vector3(16.3F + o, 0.5F, z + 2.0F),
            new Vector3(16.45F + o, 1.1F, z - 1.1F)
         };

         for (int i = 0; i < p.length - 1; i++) {
            Vector3 v = new Vector3(p[i + 1]).sub(p[i]);
            float len = v.len();
            Quaternion q = new Quaternion().setFromCross(Vector3.Y, v.nor());
            ModelInstance m = this.instance("cylinder", "29464b", false, true);
            m.transform.setToTranslation(new Vector3(p[i]).add(p[i + 1]).scl(0.5F)).rotate(q).scale(0.12F, len, 0.12F);
            this.moving.add(m);
         }
      }
   }

   private void swayingTrees() {
      this.visibleTrees = 0;
      double time = this.simulation.time();

      for (JourneyApplication.WorldTile tile : this.tiles.values()) {
         for (JourneyApplication.TreeVisual tree : tile.trees) {
            float z = (float)(tile.chunk.start + tree.z - this.origin);
            float scale = tree.scale;
            this.cullCenter.set(tree.x, 3.8F * scale, z);
            if (this.seen(this.cullCenter, 6.5F * scale)) {
               double phase = JourneySimulation.noise(tree.seed + 49L) * Math.PI * 2.0;
               float bend = (float)(Math.sin(time * 0.79 + phase) + 0.38 * Math.sin(time * 1.37 + phase * 0.73)) * (1.35F + this.wetness * 1.1F);
               float lean = (float)Math.sin(time * 0.43 + phase * 1.6) * (0.6F + this.wetness * 0.35F);
               ModelInstance crown = this.instance(tree.pine ? "spruce" : "crown" + Math.floorMod(tree.seed, 4), tree.color, false, true);
               crown.transform
                  .setToTranslation(tree.x, 2.1F * scale, z)
                  .rotate(Vector3.Z, bend)
                  .rotate(Vector3.X, lean)
                  .translate(0.0F, (tree.pine ? 2.0F : 1.6F) * scale, 0.0F)
                  .rotate(Vector3.Y, (float)(tree.seed % 360L))
                  .scale((tree.pine ? 3.7F : 4.9F) * scale, (tree.pine ? 6.0F : 4.2F) * scale, (tree.pine ? 3.7F : 4.6F) * scale);
               this.moving.add(crown);
               this.visibleTrees++;
            }
         }
      }
   }

   private float hx(float x, float z) {
      return this.humanX + (x * this.humanCos + z * this.humanSin) * this.humanScale;
   }

   private float hz(float x, float z) {
      return this.humanZ + (z * this.humanCos - x * this.humanSin) * this.humanScale;
   }

   private float packedColor(String hex) {
      Float cached = this.packedColors.get(hex);
      if (cached == null) {
         cached = Color.valueOf(hex).toFloatBits();
         this.packedColors.put(hex, cached);
      }

      return cached;
   }

   private void humanPart(String shape, String color, float x, float y, float z, float w, float h, float d) {
      if (this.pedestrianBatch != null && this.match == null) {
         this.pedestrianBatch
            .addPart(
               shape,
               this.packedColor(color),
               this.hx(x, z),
               this.humanBase + y * this.humanScale,
               this.hz(x, z),
               this.humanYaw,
               w * this.humanScale,
               h * this.humanScale,
               d * this.humanScale
            );
      } else {
         this.put(
            this.moving,
            true,
            shape,
            color,
            this.hx(x, z),
            this.humanBase + y * this.humanScale,
            this.hz(x, z),
            w * this.humanScale,
            h * this.humanScale,
            d * this.humanScale,
            this.humanYaw,
            0.0F,
            false
         );
      }
   }

   private void humanLimb(String color, float ax, float ay, float az, float bx, float by, float bz, float width) {
      if (this.pedestrianBatch != null && this.match == null) {
         this.pedestrianBatch
            .addSegment(
               "limb",
               this.packedColor(color),
               this.hx(ax, az),
               this.humanBase + ay * this.humanScale,
               this.hz(ax, az),
               this.hx(bx, bz),
               this.humanBase + by * this.humanScale,
               this.hz(bx, bz),
               width * this.humanScale
            );
      } else {
         this.segment(
            this.moving,
            true,
            "limb",
            color,
            this.hx(ax, az),
            this.humanBase + ay * this.humanScale,
            this.hz(ax, az),
            this.hx(bx, bz),
            this.humanBase + by * this.humanScale,
            this.hz(bx, bz),
            width * this.humanScale
         );
      }
   }

   private void pedestrians() {
      this.visiblePeople = 0;

      for (StreetLifeSimulation.Person person : this.simulation.pedestrians()) {
         this.humanX = this.rx(person.x);
         this.humanZ = (float)(person.z - this.origin);
         this.cullCenter.set(this.humanX, 1.0F, this.humanZ);
         if (this.seen(this.cullCenter, 2.3F)) {
            this.humanYaw = (float)person.heading;
            double radians = Math.toRadians(person.heading);
            this.humanSin = (float)Math.sin(radians);
            this.humanCos = (float)Math.cos(radians);
            this.humanScale = 0.94F + (float)JourneySimulation.noise(person.id * 23L + 7L) * 0.13F;
            this.humanBase = this.avenue && Math.abs(person.x) < 0.7 ? 0.3F : (Math.abs(person.x) < 6.1 ? 0.16F : 0.28F);
            double seen = person.speed * (this.avenue && person.state == StreetLifeSimulation.State.CROSSING ? StreetLifeSimulation.warp(person.x) : 1.0);
            this.figure(person.id, person.style, (float)Math.min(1.0, seen / 1.2), (float)person.walkingPhase, 0);
            this.visiblePeople++;
            double ahead = person.z - this.simulation.position();
            if (!(Math.abs(person.x) < 6.1) || !(ahead > 1.5) || !(ahead < 13.0) || !(Math.abs(this.humanX - this.rx(this.simulation.lateral())) < 4.5F)) {
               this.chatter("chat", person.id, 29.0, 0.15);
            } else if (this.simulation.speed() > 3.5) {
               if (Math.floorMod(person.id, 3) == 0) {
                  this.overlays
                     .say(this.camera, "angry", Math.floorMod(person.id, 97), this.humanX, this.humanBase + 1.82F * this.humanScale, this.humanZ, 0.6F, 1.4F);
               }
            } else if (this.simulation.speed() < 0.4) {
               this.chatter("cross", person.id, 7.0, 0.5);
            }
         }
      }

      if (this.expressway) {
         this.ambientPeople();
      }
   }

   private void ambientPeople() {
      double time = this.simulation.time();
      this.busRiders = 0;
      this.hawkersSelling = 0;
      float hour = this.snapshot.timeHours;
      float demand = (float)this.simulation.trafficDemand();
      float activity = MathUtils.clamp((hour - 5.5F) / 1.5F, 0.0F, 1.0F) * MathUtils.clamp((22.5F - hour) / 2.0F, 0.0F, 1.0F);
      boolean evening = hour >= 18.5F || hour < 0.5F || this.avenue && hour >= 11.5F && hour < 14.5F;
      boolean marketDay = !this.avenue && this.snapshot.marketDay() && hour > 7.0F && hour < 19.0F;

      for (TrafficSimulation.Vehicle car : this.simulation.traffic()) {
         if (car.dwelling()) {
            int side = car.kind == 3 ? 1 : -1;
            JourneySimulation.Chunk at = this.simulation.chunkAt(Math.max(0.0, car.z));
            long key = at.id * 2L + (side > 0 ? 1 : 0);
            double[] call = this.stopCalls.get(key);
            if (!Float.isNaN(this.busStopZ(at, side)) && (call == null || time - call[0] > 24.0 && call[4] != car.id)) {
               long seed = car.id * 31L + at.id * 7L;
               this.stopCalls
                  .put(
                     key,
                     new double[]{
                        time,
                        this.rx(car.x) + side * 1.3,
                        car.z - side * 2.4,
                        1 + (int)(JourneySimulation.noise(seed) * 3.0),
                        car.id,
                        1 + (int)(JourneySimulation.noise(seed + 5L) * 3.0)
                     }
                  );
            }

            this.humanX = this.rx(car.x) + side * 1.35F;
            this.humanZ = (float)(car.z - this.origin) + side * 0.9F;
            this.humanBase = 0.16F;
            this.cullCenter.set(this.humanX, 1.0F, this.humanZ);
            if (this.seen(this.cullCenter, 2.3F)) {
               this.aim(side > 0 ? 90.0F : -90.0F);
               this.humanScale = 1.0F;
               this.figure(car.id * 7L + 3L, Math.floorMod(car.id, 83), 0.0F, 0.0F, 0);
               this.visiblePeople++;
            }
         }
      }

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(120.0, 260.0)) {
         for (int sidex : new int[]{-1, 1}) {
            float stop = this.busStopZ(c, sidex);
            if (!Float.isNaN(stop)) {
               float z = (float)(c.start + stop - this.origin);
               this.cullCenter.set(sidex * 13.0F, 1.2F, z);
               if (this.seen(this.cullCenter, 5.0F)) {
                  int waiting = Math.min(9, 1 + Math.round(3.4F * demand * activity));
                  double[] callx = this.stopCalls.get(c.id * 2L + (sidex > 0 ? 1 : 0));
                  float age = callx == null ? 1000000.0F : (float)(time - callx[0]);
                  float doorX = callx == null ? 0.0F : (float)callx[1];
                  float doorZ = callx == null ? 0.0F : (float)(callx[2] - this.origin);
                  if (callx != null && age > 26.0F) {
                     this.stopCalls.remove(c.id * 2L + (sidex > 0 ? 1 : 0));
                     callx = null;
                  }

                  for (int k = 0; k < waiting; k++) {
                     long id = c.seed * 41L + sidex * 7 + k * 271L;
                     float px = sidex * (12.3F + k % 3 * 0.55F);
                     float pz = z - 2.6F + k * 0.62F + (float)JourneySimulation.noise(id + 1L) * 0.2F;
                     float size = 0.92F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.13F;
                     float facing = sidex > 0
                        ? -90.0F + (float)(JourneySimulation.noise(id + 2L) - 0.5) * 50.0F
                        : 90.0F + (float)(JourneySimulation.noise(id + 2L) - 0.5) * 50.0F;
                     float walk = 0.0F;
                     if (callx != null && k < (int)callx[5]) {
                        float t = age - (1.2F + k * 0.7F);
                        if (t >= 1.5F && age < 17.0F) {
                           continue;
                        }

                        if (t >= 0.0F && t < 1.5F) {
                           float u = t / 1.5F;
                           facing = (float)Math.toDegrees(Math.atan2(doorX - px, doorZ - pz));
                           px += (doorX - px) * u;
                           pz += (doorZ - pz) * u;
                           walk = 1.0F;
                           size *= Math.min(1.0F, (1.5F - t) / 0.25F);
                        } else if (age >= 17.0F && age < 24.0F) {
                           float u = (24.0F - age) / 7.0F;
                           float from = (k % 2 == 0 ? 1 : -1) * 10 * u;
                           pz += from;
                           facing = from > 0.0F ? 180.0F : 0.0F;
                           walk = 1.0F;
                           size *= Math.min(1.0F, (1.0F - u) / 0.12F);
                        }
                     }

                     this.humanX = px;
                     this.humanZ = pz;
                     this.humanBase = 0.27F;
                     this.aim(facing);
                     this.humanScale = size;
                     this.figure(id, Math.floorMod(id, 79), walk, (float)(time * 4.6 + id % 7L), 0);
                     this.visiblePeople++;
                  }

                  if (callx != null) {
                     for (int j = 0; j < (int)callx[3]; j++) {
                        float tx = age - (0.5F + j * 0.6F);
                        if (!(tx < 0.0F) && !(tx > 8.5F)) {
                           long id = (long)callx[4] * 53L + c.id * 11 + j * 97L;
                           int way = j % 3 == 2 ? sidex : -sidex;
                           float kerb = sidex * (13.0F + j * 0.35F);
                           float px;
                           float pz;
                           float facing;
                           if (tx < 1.1F) {
                              float u = tx / 1.1F;
                              px = doorX + (kerb - doorX) * u;
                              pz = doorZ + way * 0.5F * u;
                              facing = sidex > 0 ? 90.0F : -90.0F;
                           } else {
                              px = kerb;
                              pz = doorZ + way * (0.5F + (tx - 1.1F) * 1.35F);
                              facing = way > 0 ? 0.0F : 180.0F;
                           }

                           this.humanX = px;
                           this.humanZ = pz;
                           this.humanBase = tx < 0.45F ? 0.16F : 0.27F;
                           this.aim(facing);
                           this.humanScale = (0.93F + (float)JourneySimulation.noise(id + 3L) * 0.12F)
                              * Math.min(1.0F, Math.min(tx / 0.2F, (8.5F - tx) / 0.9F));
                           this.figure(id, Math.floorMod(id, 73), 1.0F, (float)(time * 4.8 + j * 2.1), 0);
                           this.visiblePeople++;
                           this.busRiders++;
                        }
                     }
                  }
               }
            }
         }

         float stand = this.nightStandZ(c);
         if (evening && !Float.isNaN(stand)) {
            float z = (float)(c.start + stand - this.origin);
            this.cullCenter.set(-13.0F, 1.2F, z);
            if (this.seen(this.cullCenter, 4.0F)) {
               for (int k = 0; k < 4; k++) {
                  long id = c.seed * 43L + k * 311L;
                  this.humanX = -(11.3F + (k == 0 ? 2.5F : 0.8F));
                  this.humanZ = z + (k == 0 ? 0.3F : -1.1F + k * 0.75F);
                  this.humanBase = 0.27F;
                  this.aim(k == 0 ? 90.0F : -90.0F);
                  this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.1F;
                  this.figure(id, Math.floorMod(id, 71), 0.0F, 0.0F, 0);
                  this.visiblePeople++;
               }
            }
         }

         if (marketDay && this.district(c) == 0 && c.terrain != JourneySimulation.Terrain.BRIDGE && c.terrain != JourneySimulation.Terrain.TUNNEL) {
            boolean town = c.terrain == JourneySimulation.Terrain.TOWN;
            float junction = (float)(c.stopLine() + 10.0 - c.start);

            for (int k = 0; k < (int)(c.length / 9.0); k++) {
               long id = c.seed * 47L + k * 193L;
               float local = 4 + k * 9 + (float)JourneySimulation.noise(id + 1L) * 5.0F;
               if ((!town || !(Math.abs(local - junction) < 16.0F)) && !this.forecourtAt(c.start + local, 19.0) && !this.nearBusStop(c, 1, local, 7.0F)) {
                  double swing = time * (0.3 + JourneySimulation.noise(id + 3L) * 0.15) + JourneySimulation.noise(id + 4L) * 6.28;
                  float reach = 1.5F + (float)JourneySimulation.noise(id + 5L) * 1.5F;
                  this.humanX = 14.0F + (float)JourneySimulation.noise(id + 6L) * 0.5F;
                  this.humanZ = (float)(c.start + local - this.origin) + (float)Math.sin(swing) * reach;
                  this.humanBase = 0.27F;
                  this.cullCenter.set(this.humanX, 1.0F, this.humanZ);
                  if (this.seen(this.cullCenter, 2.3F)) {
                     double speed = Math.cos(swing) * reach * (0.3 + JourneySimulation.noise(id + 3L) * 0.15);
                     this.aim(Math.abs(speed) < 0.1 ? (k % 2 == 0 ? 90 : -90) : (speed > 0.0 ? 0.0F : 180.0F));
                     this.humanScale = 0.9F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.15F;
                     this.figure(id, Math.floorMod(id, 67), (float)Math.min(1.0, Math.abs(speed) / 1.2), (float)(swing * 3.1), k % 4 == 0 ? 1 : 0);
                     this.visiblePeople++;
                     this.chatter(k % 4 == 0 ? "hawk" : "chat", id, 17.0, 0.3);
                  }
               }
            }
         }

         float bridge = this.footbridgeZ(c);
         if (!Float.isNaN(bridge)) {
            float z = (float)(c.start + bridge - this.origin);
            float span = 13.5F;
            this.cullCenter.set(0.0F, 7.0F, z);
            if (this.seen(this.cullCenter, span + 2.0F)) {
               for (int kx = 0; kx < 2 + Math.round(7.0F * activity); kx++) {
                  long id = c.seed * 31L + kx * 977L;
                  double pace = 1.0 + JourneySimulation.noise(id + 1L) * 0.5;
                  double lap = 4.0F * span / pace;
                  double u = (time + JourneySimulation.noise(id + 2L) * lap) % lap / lap;
                  boolean out = u < 0.5;
                  this.humanX = (float)((out ? u * 4.0 - 1.0 : 3.0 - u * 4.0) * span);
                  this.humanZ = z + (kx % 3 - 1) * 0.7F;
                  this.humanBase = 6.36F;
                  this.aim(out ? 90.0F : -90.0F);
                  this.humanScale = 0.94F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.13F;
                  this.figure(id, Math.floorMod(id, 97), 1.0F, (float)(time * pace * 3.4 + id % 7L), 0);
                  this.visiblePeople++;
               }
            }
         }

         if (!this.avenue) {
            int district = this.district(c);
            if (c.terrain == JourneySimulation.Terrain.TOWN && district != 2) {
               float line = (float)(c.stopLine() - this.origin);
               this.cullCenter.set(0.0F, 1.0F, line + 8.0F);
               if (this.seen(this.cullCenter, 34.0F)) {
                  for (int kx = 0; kx < 10; kx++) {
                     if (!(JourneySimulation.noise(c.seed * 17L + kx * 613L + 9L) > activity * 1.05F)) {
                        long id = c.seed * 17L + kx * 613L;
                        boolean oncoming = kx >= 6;
                        float x = (kx % 2 == 0 ? 4.17F : 7.73F) * (oncoming ? -1 : 1);
                        float base = oncoming ? line + 20.0F + 4.0F + (kx - 6) / 2 * 6.0F + kx % 2 * 2.5F : line - 4.0F - kx / 2 * 5.5F - kx % 2 * 2.2F;
                        double swing = time * (0.34 + JourneySimulation.noise(id + 3L) * 0.14) + JourneySimulation.noise(id + 4L) * 6.28;
                        float reach = 1.6F + (float)JourneySimulation.noise(id + 5L) * 1.1F;
                        float want = base + (float)Math.sin(swing) * reach;
                        float carX = 0.0F;
                        float carZ = 0.0F;
                        float nearest = 9.0F;
                        boolean selling = false;
                        float[] spot = this.hawkerAt.get(id);
                        if (spot == null || time - spot[1] > 3.0 || time < spot[1]) {
                           spot = new float[]{want, (float)time};
                           this.hawkerAt.put(id, spot);
                        }

                        for (TrafficSimulation.Vehicle carx : this.simulation.traffic()) {
                           if (!carx.crossing() && !(carx.speed > 0.25) && carx.kind == (oncoming ? 0 : 3) && carx.modelIndex != 8) {
                              float cx = this.rx(carx.x);
                              float cz = (float)(carx.z - this.origin) + (oncoming ? -0.5F : 0.5F);
                              if (!(Math.abs(cx - x) > 2.5F)
                                 && !(Math.abs(cx - x) < 0.9F)
                                 && !(Math.abs(cz - spot[0]) > nearest)
                                 && (oncoming ? !(cz < line + 19.0F) : !(cz > line + 1.0F))) {
                                 nearest = Math.abs(cz - spot[0]);
                                 carX = cx;
                                 carZ = cz;
                                 selling = true;
                              }
                           }
                        }

                        if (!oncoming && this.simulation.waiting()) {
                           float cx = this.rx(this.simulation.lateral());
                           float cz = (float)(this.simulation.position() - this.origin) + 0.5F;
                           if (Math.abs(cx - x) < 2.5F && Math.abs(cx - x) > 0.9F && Math.abs(cz - spot[0]) < 12.0F) {
                              carX = cx;
                              carZ = cz;
                              selling = true;
                           }
                        }

                        if (selling) {
                           want = carZ;
                        }

                        float step = (float)Math.min(0.1, Math.max(0.0, time - spot[1])) * 1.7F;
                        float move = MathUtils.clamp(want - spot[0], -step, step);
                        float pace = step > 0.0F ? Math.abs(move) / step : 0.0F;
                        spot[0] += move;
                        spot[1] = (float)time;
                        this.humanX = x;
                        this.humanZ = spot[0];
                        this.humanBase = 0.16F;
                        this.cullCenter.set(this.humanX, 1.0F, this.humanZ);
                        if (this.seen(this.cullCenter, 2.3F)) {
                           boolean there = selling && Math.abs(want - spot[0]) < 0.25F;
                           this.aim(there ? (carX > x ? 90 : -90) : (pace > 0.15F ? (move > 0.0F ? 0 : 180) : (oncoming ? 0 : 180)));
                           this.humanScale = 0.92F + (float)JourneySimulation.noise(id * 23L + 7L) * 0.12F;
                           this.figure(
                              id, Math.floorMod(id, 89), Math.min(1.0F, pace), (float)(swing * 3.1 + spot[0] * 2.2F), there ? 2 : 1 + Math.floorMod(id, 3)
                           );
                           this.visiblePeople++;
                           if (there) {
                              this.hawkersSelling++;
                              this.chatter("hawk", id, 7.0, 0.7);
                              double beat = (time + JourneySimulation.noise(id + 8L) * 6.0) % 6.5;
                              if (beat < 1.1) {
                                 float u = (float)(beat / 1.1);
                                 float sidexx = carX > x ? 1.0F : -1.0F;
                                 this.put(
                                    this.moving,
                                    true,
                                    "box",
                                    BRIGHTS[Math.floorMod(id, BRIGHTS.length)],
                                    x + sidexx * (0.42F + u * (Math.abs(carX - x) - 1.35F)),
                                    1.22F + 0.18F * MathUtils.sin((float) Math.PI * u),
                                    spot[0],
                                    0.16F,
                                    0.2F,
                                    0.16F,
                                    0.0F,
                                    0.0F,
                                    false
                                 );
                              }
                           }
                        }
                     }
                  }
               }
            }
         } else if (c.terrain != JourneySimulation.Terrain.BRIDGE) {
            this.sidewalkWalkers(c, time, activity, demand);
         }
      }

      if (this.busRiders > 0) {
         this.busRiderFrames++;
      }

      if (this.hawkersSelling > 0) {
         this.hawkerSaleFrames++;
      }

      if (this.hawkerAt.size() > 600) {
         this.hawkerAt.clear();
      }
   }

   private void aim(float heading) {
      this.humanYaw = heading;
      double radians = Math.toRadians(heading);
      this.humanSin = (float)Math.sin(radians);
      this.humanCos = (float)Math.cos(radians);
   }

   private void figure(long id, int style, float motion, float phase, int carry) {
      if (this.decals != null && this.match == null && this.shadowDecalMat != null) {
         float shadowY = Math.max(this.humanBase + 0.025F, this.expressway && this.humanBase < 0.22F ? 0.212F : 0.0F);
         this.addDecal(this.shadowDecalMat, this.humanX, shadowY, this.humanZ, 0.0F, 0.95F * this.humanScale, 0.95F * this.humanScale);
      }

      boolean woman = JourneySimulation.noise(id * 31L + style * 7L + 3L) < 0.48;
      float build = 0.93F + (float)JourneySimulation.noise(id * 17L + 5L) * 0.15F;
      double pick = JourneySimulation.noise(id * 13L + 9L);
      double dress = JourneySimulation.noise(id * 19L + style * 3L + 1L);
      double head = JourneySimulation.noise(id * 23L + 11L);
      String skin = this.avenue ? SKINS[Math.floorMod((int)id * 17, SKINS.length)] : SKINS[pick < 0.5 ? 3 : (pick < 0.88 ? 2 : (pick < 0.96 ? 1 : 0))];
      String shirt = SHIRTS[Math.floorMod(style, SHIRTS.length)];
      String bright = BRIGHTS[Math.floorMod(style * 5 + (int)(id % 7L), BRIGHTS.length)];
      String coat = COATS[Math.floorMod(style * 3 + (int)(id % 5L), COATS.length)];
      String top = this.avenue ? (dress < 0.45 ? coat : shirt) : (dress < 0.72 ? bright : shirt);
      String bottom = TROUSERS[Math.floorMod(style + (int)(id % 3L), TROUSERS.length)];
      String hair = this.avenue ? HAIR[(int)(JourneySimulation.noise(id * 29L + 2L) * HAIR.length)] : HAIR[(int)(JourneySimulation.noise(id * 29L + 2L) * 3.0)];
      String shoe = SHOES[Math.floorMod(style + (int)(id % 4L), SHOES.length)];
      int wear = woman
         ? (this.avenue ? (dress < 0.2 ? 3 : (dress < 0.42 ? 2 : 0)) : (dress < 0.42 ? 4 : (dress < 0.68 ? 3 : 0)))
         : (this.avenue ? (dress < 0.32 ? 2 : 0) : (dress < 0.2 ? 2 : (dress < 0.3 ? 1 : 0)));
      if (wear == 2 && !this.avenue && !woman) {
         bottom = top;
      }

      if (wear >= 3) {
         bottom = this.avenue
            ? COATS[Math.floorMod(style + 2, COATS.length)]
            : BRIGHTS[Math.floorMod(style * 5 + (int)(id % 7L) + (dress < 0.2 ? 0 : 3), BRIGHTS.length)];
      }

      boolean sleeves = wear == 2 || JourneySimulation.noise(id * 37L + 4L) < (this.avenue ? 0.7 : 0.3);
      float hip = woman ? 0.86F : 0.9F;
      float thigh = woman ? 0.41F : 0.43F;
      float shin = woman ? 0.4F : 0.42F;
      float shoulder = (woman ? 0.185F : 0.215F) * build;
      float low = 1.0F;

      for (int k = 0; k < 2; k++) {
         double beat = phase + (k > 0 ? Math.PI : 0.0);
         float angle = (float)Math.sin(beat) * 0.5F * motion;
         float bend = Math.max(0.0F, (float)Math.cos(beat - 0.35)) * 0.95F * motion;
         float lower = angle - bend;
         this.leg[k][0] = hip - thigh * (float)Math.cos(angle);
         this.leg[k][1] = thigh * (float)Math.sin(angle);
         this.leg[k][2] = this.leg[k][0] - shin * (float)Math.cos(lower);
         this.leg[k][3] = this.leg[k][1] + shin * (float)Math.sin(lower);
         this.leg[k][4] = angle;
         low = Math.min(low, this.leg[k][2]);
      }

      float rise = 0.075F - low;
      float stride = Math.abs(this.leg[0][1] - this.leg[1][1]);

      for (int k = 0; k < 2; k++) {
         float sx = (k > 0 ? 1 : -1) * (woman ? 0.075F : 0.09F) * build;
         boolean bare = wear == 1 || wear == 3;
         if (wear != 4) {
            this.humanLimb(wear == 3 ? skin : bottom, sx, hip + rise, 0.0F, sx, this.leg[k][0] + rise, this.leg[k][1], (wear == 3 ? 0.125F : 0.16F) * build);
         }

         this.humanLimb(
            !bare && wear != 4 ? bottom : skin,
            sx,
            this.leg[k][0] + rise,
            this.leg[k][1],
            sx,
            this.leg[k][2] + rise,
            this.leg[k][3],
            (!bare && wear != 4 ? 0.125F : 0.095F) * build
         );
         this.humanPart("shoe", shoe, sx, this.leg[k][2] + rise - 0.025F, this.leg[k][3] + 0.055F, 0.1F, 0.085F, 0.26F);
      }

      float body = hip + rise;
      this.humanPart("hips", bottom, 0.0F, body + 0.05F, 0.0F, (woman ? 0.35F : 0.33F) * build, 0.25F, 0.24F * build);
      if (wear == 3) {
         this.humanPart("skirt", bottom, 0.0F, body - 0.2F, 0.0F, (0.4F + stride * 0.12F) * build, 0.5F, (0.32F + stride * 0.5F) * build);
      }

      if (wear == 4) {
         this.humanPart("skirt", bottom, 0.0F, body - 0.36F, 0.0F, (0.4F + stride * 0.1F) * build, 0.84F, (0.31F + stride * 0.55F) * build);
      }

      if (wear == 2) {
         this.humanPart(
            "skirt",
            top,
            0.0F,
            body - (this.avenue ? 0.14F : 0.22F),
            0.0F,
            (0.42F + stride * 0.08F) * build,
            this.avenue ? 0.46F : 0.62F,
            (0.31F + stride * 0.4F) * build
         );
      }

      this.humanPart(woman ? "torsoF" : "torso", top, 0.0F, body + 0.36F, 0.0F, (woman ? 0.39F : 0.44F) * build, 0.58F, (woman ? 0.25F : 0.27F) * build);
      this.humanLimb(skin, 0.0F, body + 0.6F, 0.0F, 0.0F, body + 0.72F, 0.012F, 0.1F);
      float crown = body + 0.79F;
      this.humanPart("head", skin, 0.0F, crown, 0.012F, 0.19F, 0.245F, 0.215F);
      boolean umbrella = carry == 0 && this.snapshot != null && this.snapshot.weatherMode == 2 && JourneySimulation.noise(id * 43L + 17L) < 0.65;
      String cloth = BRIGHTS[Math.floorMod(style * 7 + (int)(id % 5L), BRIGHTS.length)];
      if (woman) {
         if (!this.avenue && head < 0.42 || this.avenue && head < 0.05) {
            this.humanPart("wrap", this.avenue ? coat : cloth, 0.0F, crown + 0.015F, -0.012F, 0.21F, 0.27F, 0.23F);
         } else if (head < (this.avenue ? 0.12 : 0.5)) {
            this.humanPart("sphere", this.avenue ? coat : cloth, 0.0F, crown + 0.005F, -0.035F, 0.245F, 0.285F, 0.25F);
            this.humanPart("sphere", this.avenue ? coat : cloth, 0.0F, body + 0.6F, -0.02F, 0.36F * build, 0.17F, 0.25F);
         } else {
            this.humanPart("hair", hair, 0.0F, crown + 0.012F, -0.004F, 0.208F, 0.255F, 0.236F);
            if (head < 0.7) {
               this.humanPart("sphere", hair, 0.0F, crown + 0.1F, -0.115F, 0.12F, 0.12F, 0.12F);
            } else if (head < 0.86) {
               this.humanPart("sphere", hair, 0.0F, crown - 0.1F, -0.085F, 0.21F, 0.33F, 0.12F);
            } else {
               this.humanPart("sphere", hair, 0.0F, crown + 0.04F, -0.02F, 0.27F, 0.26F, 0.27F);
            }
         }
      } else if (wear == 2 && !this.avenue) {
         this.humanPart("wrap", top, 0.0F, crown + 0.03F, -0.005F, 0.2F, 0.17F, 0.22F);
      } else if (!(head < 0.14)) {
         if (this.avenue && head < 0.36) {
            this.humanPart("hair", coat, 0.0F, crown + 0.02F, -0.002F, 0.214F, 0.27F, 0.24F);
            if (head < 0.26) {
               this.humanPart("box", coat, 0.0F, crown + 0.045F, 0.14F, 0.15F, 0.02F, 0.11F);
            }
         } else {
            this.humanPart("hair", hair, 0.0F, crown + 0.008F, -0.004F, 0.203F, 0.24F, 0.228F);
         }
      }

      if (umbrella) {
         String[] lagosCanopy = new String[]{"c8392e", "2f6fae", "e3b53c", "3d8a55"};
         String[] nycCanopy = new String[]{"232830", "2c3e55", "6e2630", "e3b53c"};
         String canopy = (this.avenue ? nycCanopy : lagosCanopy)[Math.floorMod((int)id, 4)];
         this.humanPart("cylinder", "2a2d30", 0.08F, crown + 0.14F, 0.16F, 0.03F, 0.78F, 0.03F);
         this.humanPart("cone", canopy, 0.08F, crown + 0.44F, 0.16F, 0.95F, 0.28F, 0.95F);
      }

      if (carry == 1) {
         this.humanPart("cylinder", "b8c4c9", 0.0F, crown + 0.18F, 0.0F, 0.52F, 0.11F, 0.52F);
         String[] goods = new String[]{"d94f3d", "e9c24a", "4c9a58", "f0ece0", "3f78b5", "e58a2e"};

         for (int g = 0; g < 4; g++) {
            this.humanPart(
               "sphere", goods[Math.floorMod((int)id + g, goods.length)], (g % 2 - 0.5F) * 0.2F, crown + 0.27F, (g / 2 - 0.5F) * 0.2F, 0.19F, 0.17F, 0.19F
            );
         }
      }

      if (carry == 3) {
         String[] goods = new String[]{"d94f3d", "e9c24a", "4c9a58", "f0ece0", "3f78b5", "e58a2e"};
         this.humanPart("box", goods[Math.floorMod((int)id, goods.length)], 0.0F, crown + 0.2F, 0.0F, 0.4F, 0.15F, 0.28F);
         this.humanPart("box", goods[Math.floorMod((int)id + 2, goods.length)], 0.0F, crown + 0.34F, 0.0F, 0.34F, 0.13F, 0.24F);
      }

      if (carry == 2) {
         String[] goods = new String[]{"d94f3d", "e9c24a", "4c9a58", "f0ece0", "3f78b5", "e58a2e"};
         this.humanPart("box", "6b5a45", 0.0F, body + 0.27F, 0.4F, 0.5F, 0.05F, 0.32F);

         for (int g = 0; g < 3; g++) {
            this.humanPart("box", goods[Math.floorMod((int)id + g, goods.length)], (g - 1) * 0.15F, body + 0.35F, 0.4F, 0.12F, 0.14F, 0.2F);
         }
      }

      float top0 = body + 0.555F;

      for (int k = 0; k < 2; k++) {
         int side = k > 0 ? 1 : -1;
         float angle = -this.leg[k][4] * 0.85F;
         float bend = 0.22F + 0.35F * motion * Math.max(0.0F, (float)Math.sin(angle * 2.0F));
         float ex = side * (shoulder + 0.03F);
         float ey = top0 - 0.27F * (float)Math.cos(angle);
         float ez = 0.27F * (float)Math.sin(angle);
         float wx = side * (shoulder + 0.02F);
         float wy = ey - 0.25F * (float)Math.cos(angle + bend);
         float wz = ez + 0.25F * (float)Math.sin(angle + bend);
         if (carry == 2) {
            ex = side * (shoulder + 0.03F);
            ey = top0 - 0.26F;
            ez = 0.04F;
            wx = side * 0.2F;
            wy = ey - 0.02F;
            wz = 0.3F;
         } else if (k == 1 && umbrella) {
            ex = shoulder + 0.07F;
            ey = top0 - 0.12F;
            ez = 0.1F;
            wx = 0.08F;
            wy = body + 0.62F;
            wz = 0.16F;
         } else if (k == 1 && (carry == 1 || carry == 3 || carry == 4)) {
            ex = side * (shoulder + 0.11F);
            ey = top0 + 0.12F;
            ez = 0.05F;
            wx = side * (carry == 4 ? shoulder + 0.2F : 0.17F);
            wy = crown + (carry == 4 ? 0.2F : 0.16F);
            wz = 0.08F;
         }

         this.humanLimb(top, side * shoulder, top0, 0.0F, ex, ey, ez, 0.108F * build);
         this.humanLimb(sleeves ? top : skin, ex, ey, ez, wx, wy, wz, 0.088F * build);
         float hx = wx + (wx - ex) * 0.14F;
         float hy = wy + (wy - ey) * 0.14F;
         float hz = wz + (wz - ez) * 0.14F;
         this.humanPart("sphere", skin, hx, hy, hz, 0.075F, 0.1F, 0.07F);
         if (k == 1 && carry == 0) {
            int bag = Math.floorMod(style, 5);
            if (bag == 1) {
               this.humanPart("hips", "5f4a36", hx + 0.04F, hy - 0.2F, hz, 0.1F, 0.27F, 0.34F);
            } else if (bag == 3 && woman) {
               this.humanPart("hips", BRIGHTS[Math.floorMod(style, BRIGHTS.length)], hx + 0.03F, hy - 0.14F, hz, 0.1F, 0.2F, 0.26F);
            }
         }
      }

      if (carry == 0 && this.avenue && Math.floorMod(style, 5) == 2) {
         this.humanPart("hips", COATS[Math.floorMod(style + 4, COATS.length)], 0.0F, body + 0.38F, -0.2F, 0.3F, 0.38F, 0.15F);
      }
   }

   private void parkedVehicles() {
      for (JourneySimulation.Chunk c : this.simulation.chunksNear(140.0, 280.0)) {
         if (c.terrain == JourneySimulation.Terrain.TOWN) {
            int district = this.district(c);
            float z = (float)(c.stopLine() + 10.0 - this.origin);

            for (int k = 0; k < 20; k++) {
               long id = c.seed * 53L + k * 131L;
               if (!(JourneySimulation.noise(id + 1L) > (district == 2 ? 0.4 : 0.66))) {
                  int side = k < 10 ? -1 : 1;
                  int row = k % 10;
                  boolean far = row >= 5;
                  float x = side * (20.3F + row % 5 * 6.3F);
                  float offset = far ? 4.85F : -4.85F;
                  this.cullCenter.set(x, 1.2F, z + offset);
                  if (this.seen(this.cullCenter, 4.0F)) {
                     double type = JourneySimulation.noise(id + 2L);
                     int model = this.avenue
                        ? (type < 0.3 ? 9 : (type < 0.4 ? 4 : Math.floorMod(id, 3)))
                        : (
                           district == 0
                              ? (type < 0.5 ? 7 : (type < 0.66 ? 3 : (type < 0.74 ? 8 : Math.floorMod(id, 3))))
                              : (type < 0.12 ? 4 : Math.floorMod(id, 3))
                        );
                     String paint = this.drawnPaint(model, FLYOVER_PAINT[(int)(JourneySimulation.noise(id + 5L) * FLYOVER_PAINT.length)]);
                     if (model == 9) {
                        this.cabLight(id, this.drawnModel(model, id), x, z + offset, far ? -90.0F : 90.0F, 0.13F);
                     }

                     this.moving
                        .add(
                           this.vehicles
                              .pose(
                                 -200000L - (c.id * 64L + k),
                                 this.drawnModel(model, id),
                                 paint,
                                 x,
                                 z + offset,
                                 far ? -90.0F : 90.0F,
                                 0.0,
                                 0.0F,
                                 0.0F,
                                 false,
                                 0.0F,
                                 false,
                                 0.0F,
                                 0.0F,
                                 0.0F,
                                 Math.abs(z + offset - (float)(this.simulation.position() - this.origin))
                              )
                        );
                  }
               }
            }
         }
      }
   }

   private void flyoverTraffic(float night) {
      double time = this.simulation.time();
      float span = 416.0F;
      float deck = 8.45F;

      for (JourneySimulation.Chunk c : this.simulation.chunksNear(140.0, 300.0)) {
         if (c.terrain == JourneySimulation.Terrain.TUNNEL) {
            int kind = this.simulation.interchange(c);
            if (kind != 2 && (kind == 1 || !this.avenue)) {
               boolean under = kind == 1;
               deck = under ? 0.13F : 8.45F;
               float z = (float)(c.start + (under ? c.length * 0.5 : 60.0) - this.origin);
               int perLane = Math.max(3, Math.min(7, (int)Math.round(3.0 * this.simulation.trafficDemand() + 1.0)));

               for (int lane = 0; lane < 4; lane++) {
                  boolean east = lane < 2;
                  float offset = (lane % 2 == 0 ? 1.55F : 4.45F) * (east ? -1 : 1);
                  double speed = lane % 2 == 0 ? 8.6 : 7.1;

                  for (int k = 0; k < perLane; k++) {
                     long id = c.seed * 13L + lane * 101 + k * 7;
                     double along = (time * speed + (k + JourneySimulation.noise(id + 1L) * 0.5) * span / perLane + lane * 37) % span;
                     float x = (float)(east ? along - span * 0.5 : span * 0.5 - along);
                     if (!under || !(Math.abs(x) < 14.0F)) {
                        this.cullCenter.set(x, deck + 1.5F, z + offset);
                        if (this.seen(this.cullCenter, 8.0F)) {
                           double type = JourneySimulation.noise(id + 3L);
                           int model = type < 0.2
                              ? 3
                              : (type < 0.3 ? 4 : (type < 0.36 ? 5 : (type < 0.44 && lane % 2 == 1 ? 6 : (type < 0.52 ? 8 : Math.floorMod(id, 3)))));
                           if (lane % 2 == 0 && model == 5) {
                              model = 1;
                           }

                           String paint = model >= 3 && model <= 5 ? null : FLYOVER_PAINT[(int)(JourneySimulation.noise(id + 5L) * FLYOVER_PAINT.length)];
                           ModelInstance visual = this.vehicles
                              .pose(
                                 -100000L - (c.id * 64L + lane * 8 + k),
                                 model,
                                 paint,
                                 x,
                                 z + offset,
                                 east ? 90.0F : -90.0F,
                                 time * speed + k * 31,
                                 (float)speed,
                                 0.0F,
                                 false,
                                 night,
                                 false,
                                 0.0F,
                                 0.0F,
                                 0.0F,
                                 Math.abs(z + offset - (float)(this.simulation.position() - this.origin))
                              );
                           visual.transform.val[13] = visual.transform.val[13] + (deck - 0.13F);
                           this.moving.add(visual);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void movingWorld() {
      this.moving.clear();
      this.rain.clear();
      this.decals.clear();
      this.decalCursor = 0;
      ((BlendingAttribute)this.shadowDecalMat.get(BlendingAttribute.Type)).opacity = 0.52F * (1.0F - 0.42F * this.night);
      ((BlendingAttribute)this.lampPoolMat.get(BlendingAttribute.Type)).opacity = this.night * (0.28F + 0.14F * this.wetness);
      ((BlendingAttribute)this.headlightPoolMat.get(BlendingAttribute.Type)).opacity = this.night * (0.3F + 0.12F * this.wetness);
      ((BlendingAttribute)this.brakePoolMat.get(BlendingAttribute.Type)).opacity = 0.16F + this.night * 0.28F;
      ((BlendingAttribute)this.cyanPoolMat.get(BlendingAttribute.Type)).opacity = this.night * (0.32F + 0.12F * this.wetness);
      this.poolUsed.clear();
      this.vehicles.beginFrame();
      this.craftModels.beginFrame();
      if (this.pedestrianBatch != null) {
         this.pedestrianBatch.begin();
      }

      this.swayingTrees();
      this.pedestrians();
      float z = (float)(this.simulation.position() - this.origin);
      float roadY = this.expressway ? 0.21F : 0.055F;
      if (this.snapshot.carColor != this.heroColor) {
         this.heroColor = this.snapshot.carColor;
         this.heroPaint = this.heroColor < 0 ? null : String.format("%06x", this.heroColor);
      }

      float heroX = this.rx(this.simulation.lateral());
      float heroHeading = (float)this.simulation.heading();
      boolean heroBraking = this.simulation.acceleration() < -0.1 || this.simulation.waiting();
      float curve = (float)(this.simulation.curvature(this.simulation.position() + 3.0) * Math.min(1.0, this.simulation.speed() / 3.0));
      double heroCurMetricLat = this.simulation.metricLateral();
      double heroLatVel = Double.isFinite(this.lastHeroMetricLateral) && this.lastFrameDt > 1.0E-4F
         ? (heroCurMetricLat - this.lastHeroMetricLateral) / this.lastFrameDt
         : 0.0;
      double heroLatAccel = this.lastFrameDt > 1.0E-4F ? (heroLatVel - this.lastHeroMetricLatVel) / this.lastFrameDt : 0.0;
      this.lastHeroMetricLateral = heroCurMetricLat;
      this.lastHeroMetricLatVel = heroLatVel;
      double heroSpeed = this.simulation.speed();
      double heroCurve = this.simulation.curvature(this.simulation.position());
      this.heroBody
         .step(
            this.snapshot.paused ? 0.0 : this.lastFrameDt,
            this.simulation.acceleration(),
            heroSpeed * heroSpeed * heroCurve + heroLatAccel,
            heroSpeed,
            this.simulation.position(),
            BodyResponse.Profile.forModel(this.snapshot.carModel)
         );
      ModelInstance hero = this.vehicles
         .pose(
            -1L,
            this.snapshot.carModel,
            this.heroPaint,
            heroX,
            z,
            heroHeading,
            this.simulation.position(),
            (float)this.simulation.speed(),
            (float)this.simulation.wheelSteering() + MathUtils.clamp(curve * 3600.0F, -9.0F, 9.0F),
            heroBraking,
            this.night,
            true,
            (float)this.heroBody.pitchDeg(),
            (float)this.heroBody.rollDeg(),
            (float)this.heroBody.heaveM(),
            0.0F
         );
      this.moving.add(hero);
      this.addDecal(this.shadowDecalMat, heroX, roadY, z, heroHeading, 2.9F, 5.8F);
      float heroSn = MathUtils.sinDeg(heroHeading);
      float heroCs = MathUtils.cosDeg(heroHeading);
      if (this.night > 0.06F) {
         this.addDecal(this.headlightPoolMat, heroX + heroSn * 9.5F, roadY + 0.005F, z + heroCs * 9.5F, heroHeading, 5.4F, 15.0F);
      }

      if (heroBraking) {
         this.addDecal(this.brakePoolMat, heroX - heroSn * 3.6F, roadY + 0.004F, z - heroCs * 3.6F, heroHeading, 3.6F, 4.4F);
      }

      this.heroSignalsAndDoors();
      ModelInstance plate = this.vehicles.plate(hero, this.snapshot.carModel, this.snapshot.carPlate, this.expressway);
      if (plate != null) {
         this.moving.add(plate);
      }

      if (this.expressway) {
         if (this.avenue) {
            this.elevatedTrain(this.night);
         }

         this.flyoverTraffic(this.night);
         this.parkedVehicles();
         this.shipping(this.night);
         this.aircraft(this.night);
         this.setPieceTraffic(this.night);
         this.stationVehicles();
         this.chargingDriver();
         this.farePeople(this.night);
         this.eventLife(this.night);
         this.stadiumLife(this.night);
         this.beasts(this.night);
         if (LINEUP) {
            this.lineUp();
         }
      }

      for (JourneySimulation.Chunk chunk : this.simulation.chunksNear(240.0, 320.0)) {
         if (chunk.terrain == JourneySimulation.Terrain.TOWN) {
            this.light(chunk, this.rx(-6.5));
            this.light(chunk, this.rx(6.5));
         }
      }

      CityPack activePack = this.simulation.isPackBacked() && this.simulation.chapterPlan() instanceof PackChapterPlan
         ? ((PackChapterPlan)this.simulation.chapterPlan()).pack()
         : null;
      boolean clipOpenChapterTraffic = activePack != null && !activePack.closed();
      double openChapterMaxZ = clipOpenChapterTraffic ? activePack.length() - 4.0 : Double.POSITIVE_INFINITY;

      for (TrafficSimulation.Vehicle car : this.simulation.traffic()) {
         if (clipOpenChapterTraffic && (car.z < 0.0 || car.z > openChapterMaxZ)) {
            continue;
         }
         float localZ = (float)(car.z - this.origin);
         String paint = this.drawnPaint(car.modelIndex, car.color);
         int body = this.drawnModel(car.modelIndex, car.id);
         float carX = this.rx(car.lateral());
         float yaw = (float)car.yaw;
         if (car.kind == 0 && !car.police() && Math.floorMod(car.id, 3) == 0) {
            float over = this.forkShift(car.z);
            if (over < 0.0F) {
               continue;
            }

            if (over > 0.0F) {
               carX -= over;
               yaw += this.forkTurn;
            }
         }

         float carSteer = 0.0F;
         if (car.drift() != 0.0) {
            double worldDrift = car.drift() * (this.expressway ? TrafficSimulation.expresswaySlope(car.lateral()) : 1.0);
            yaw = (float)Math.toDegrees(Math.atan2(worldDrift, car.kind == 0 ? -Math.max(3.0, car.speed) : Math.max(3.0, car.speed)));
            carSteer = MathUtils.clamp((float)(worldDrift * 12.0), -22.0F, 22.0F);
         }

         ModelInstance visual = this.vehicles
            .pose(
               car.id,
               body,
               paint,
               carX,
               localZ,
               yaw,
               car.distance,
               (float)car.speed,
               carSteer,
               car.speed < 0.1,
               this.night,
               false,
               (float)car.pitchDeg(),
               (float)car.rollDeg(),
               (float)car.heaveM(),
               (float)Math.abs(car.z - this.simulation.position())
            );
         if (car.drift() != 0.0 || car.dwelling()) {
            boolean on = (this.simulation.time() * 1.5 + Math.floorMod(car.id, 7) * 0.13) % 1.0 < 0.5;
            double going = (this.rx(car.lateral() + car.drift()) - carX) * Math.cos(Math.toRadians(car.yaw));
            this.vehicles.signal(car.id, on && (car.dwelling() || going > 0.0), on && (car.dwelling() || going < 0.0));
         }

         this.cullCenter.set(carX, 1.5F, localZ);
         if (this.seen(this.cullCenter, (float)car.halfLength() + 2.0F)) {
            this.moving.add(visual);
            float cw = Math.max(2.1F, (float)car.halfWidth() * 2.55F);
            float cl = Math.max(3.6F, (float)car.halfLength() * 2.45F);
            this.addDecal(this.shadowDecalMat, carX, roadY, localZ, yaw, cw, cl);
            if (Math.abs(car.z - this.simulation.position()) < 130.0) {
               float sn = MathUtils.sinDeg(yaw);
               float cs = MathUtils.cosDeg(yaw);
               if (this.night > 0.06F) {
                  float ahead = (float)car.halfLength() + 6.0F;
                  this.addDecal(this.headlightPoolMat, carX + sn * ahead, roadY + 0.005F, localZ + cs * ahead, yaw, 4.4F, 11.5F);
               }

               if (car.speed < 0.1) {
                  float behind = (float)car.halfLength() + 1.5F;
                  this.addDecal(this.brakePoolMat, carX - sn * behind, roadY + 0.004F, localZ - cs * behind, yaw, 3.2F, 3.6F);
               }
            }

            if (car.modelIndex == 9) {
               this.cabLight(car.id, body, carX, localZ, yaw, 0.13F);
            }

            if (car.police()) {
               this.policeLights(car.id, carX, localZ, yaw, this.night);
            }
         }
      }

      if (this.night > 0.06F) {
         for (JourneyApplication.WorldTile tile : this.tiles.values()) {
            if (tile.chunk.end() > this.simulation.position() - 250.0 && tile.chunk.start < this.simulation.position() + 320.0) {
               for (JourneyApplication.LampPool lp : tile.lampPools) {
                  float pz = (float)(tile.chunk.start + lp.z - this.origin);
                  this.cullCenter.set(lp.x, lp.y, pz);
                  if (this.seen(this.cullCenter, lp.radius)) {
                     this.addDecal(lp.cyan ? this.cyanPoolMat : this.lampPoolMat, lp.x, lp.y, pz, 0.0F, lp.radius, lp.radius);
                  }
               }
            }
         }
      }

      this.vehicles.endFrame();
      ArrayIterator var17 = this.craftModels.endFrame().iterator();

      while (var17.hasNext()) {
         CraftModels.Craft each = (CraftModels.Craft)var17.next();
         this.moving.add(each.model);
      }

      this.hose();
      if (this.snapshot.mediaActive) {
         double t = this.simulation.time();
         float beat = 0.5F + 0.5F * (float)Math.sin(t * 7.8);
         if (this.musicGlowMat != null) {
            ((BlendingAttribute)this.musicGlowMat.get(BlendingAttribute.Type)).opacity = (0.12F + 0.14F * beat) * (0.55F + 0.45F * this.night);
            this.addDecal(this.musicGlowMat, heroX, roadY + 0.006F, z, heroHeading, 3.8F + 0.7F * beat, 6.6F + 0.8F * beat);
         }

         String[] eqColors = new String[]{"f6c953", "ff7c4c", "5ce1e6", "7cff6b", "ff5c8a"};

         for (JourneyApplication.WorldTile tile : this.tiles.values()) {
            if (tile.chunk.end() > this.simulation.position() - 120.0 && tile.chunk.start < this.simulation.position() + 180.0) {
               for (JourneyApplication.MediaBoard board : tile.mediaBoards) {
                  float bz = (float)(tile.chunk.start + board.z - this.origin);
                  this.cullCenter.set(board.x, board.y, bz);
                  if (Math.abs(tile.chunk.start + board.z - this.simulation.position()) < 150.0 && this.seen(this.cullCenter, board.w)) {
                     float barAreaH = board.h * 0.35F;
                     float barBaseY = board.y - board.h * 0.44F;
                     float barThick = Math.max(0.24F, board.w * 0.12F);

                     for (int b = 0; b < 5; b++) {
                        float amp = 0.25F + 0.75F * Math.abs((float)Math.sin(t * (5.2 + b * 1.1) + board.z * 0.13 + b * 0.9));
                        float bh = Math.max(0.25F, barAreaH * amp);
                        float offset = (b - 2) * (board.w * 0.17F);
                        if (board.facing == 0) {
                           this.put(this.moving, true, "box", eqColors[b], board.x + offset, barBaseY + bh * 0.5F, bz - 0.04F, barThick, bh, 0.08F, 0.0F, 0.0F, true);
                        } else {
                           this.put(
                              this.moving,
                              true,
                              "box",
                              eqColors[b],
                              board.x + board.facing * 0.06F,
                              barBaseY + bh * 0.5F,
                              bz + offset,
                              0.08F,
                              bh,
                              barThick,
                              0.0F,
                              0.0F,
                              true
                           );
                        }
                     }
                  }
               }
            }
         }
      }

      if (this.snapshot.weatherMode == 2) {
         if (this.isNycSnow()) {
            double t = this.simulation.time();

            for (int i = 0; i < 80; i++) {
               float x = (float)(JourneySimulation.noise(i * 17 + 23) * 55.0 - 25.0) + (float)Math.sin(t * 1.4 + i) * 1.4F;
               float zz = z + (float)(JourneySimulation.noise(i * 37 + 11) * 75.0 - 20.0);
               float y = 1.0F + (float)((JourneySimulation.noise(i * 11) * 20.0 - t * 3.2) % 20.0 + 20.0) % 20.0F;
               this.put(this.rain, true, "sphere", "f2f6ff", x, y, zz, 0.11F, 0.11F, 0.11F, 0.0F, 0.0F, false);
            }
         } else {
            for (int i = 0; i < 65; i++) {
               float x = (float)(JourneySimulation.noise(i * 17 + 23) * 55.0 - 25.0);
               float zz = z + (float)(JourneySimulation.noise(i * 37 + 11) * 75.0 - 20.0);
               float y = 1.0F + (float)((JourneySimulation.noise(i * 11) * 20.0 - this.simulation.time() * 11.0) % 20.0 + 20.0) % 20.0F;
               this.put(this.rain, true, "cylinder", "b2c6bd", x, y, zz, 0.025F, 0.9F, 0.025F, 0.0F, -10.0F, false);
            }
         }
      }

      if (this.pedestrianBatch != null) {
         if (this.expressway && !this.avenue && this.flags.isEnabled(FlagSet.MOMENTS_LAGOS)) {
            if (this.upNepa.cheerBubbleActive() && this.overlays != null) {
               this.overlays.say(this.camera, "up_nepa", 0, 12.6F, 1.85F, z + 6.0F, 1.0F, LagosMoments.UP_NEPA_CHEER_DURATION_S);
            }
         } else if (this.expressway && this.avenue && this.flags.isEnabled(FlagSet.MOMENTS_NYC)) {
            List<JourneySimulation.Chunk> nearChunks = this.simulation.chunksNear(120.0, 200.0);
            for (NycMoments.SteamPuff puff : NycMoments.planSteamPuffs(nearChunks, this.origin, this.simulation.time(), this.flags)) {
               this.overlays.steam(puff.x, puff.y, puff.z, puff.size, puff.alpha);
            }
            for (NycMoments.GratePool gp : NycMoments.planSubwayGrates(nearChunks, this.origin, this.night, this.flags)) {
               this.overlays.pool(gp.x, gp.y, gp.z, gp.size, 0.98F, 0.72F, 0.36F, gp.strength);
            }
            List<MomentPlan> nycResolved = this.momentDirector.planVisible(
               "nyc",
               this.simulation.isPackBacked(),
               this.simulation.profile().seed,
               FORCED_EVENT,
               nearChunks,
               this.snapshot.timeHours,
               this.night,
               this.snapshot.batteryPercent,
               this.snapshot.charging,
               false,
               false,
               this.flags
            );
            for (MomentPlan plan : nycResolved) {
               if (plan.kind() == MomentPlan.Kind.NYC_STOOP_TRIO) {
                  for (JourneySimulation.Chunk c : nearChunks) {
                     if (c.id == plan.chunkId()) {
                        long baseId = 900_000L + c.id * 8L;
                        int idx = 0;
                        for (NycMoments.StoopFigure fig : NycMoments.planStoopTrio(c, this.origin, this.flags)) {
                           this.eventPerson(baseId + idx++, fig.x, fig.z, fig.yawDeg, false, 0.0);
                        }
                        break;
                     }
                  }
               }
            }
         }
         this.pedestrianBatch.end();
      }
   }

   private static void tint(float[] c, float r, float g, float b) {
      c[0] = r;
      c[1] = g;
      c[2] = b;
   }

   private static void blend(float[] c, float r, float g, float b, float t) {
      c[0] += (r - c[0]) * t;
      c[1] += (g - c[1]) * t;
      c[2] += (b - c[2]) * t;
   }

   private boolean isWinterMonth() {
      return this.snapshot != null && (this.snapshot.month == 12 || this.snapshot.month == 1 || this.snapshot.month == 2);
   }

   private boolean isNycSnow() {
      return this.avenue && this.snapshot != null && this.snapshot.weatherMode == 2 && this.isWinterMonth();
   }

   private boolean isLagosHarmattan() {
      return !this.avenue && this.snapshot != null && this.isWinterMonth() && this.snapshot.weatherMode != 2;
   }

   private void lighting(float dt) {
      boolean nycSnow = this.isNycSnow();
      boolean harmattanOn = this.isLagosHarmattan();
      float targetWet = nycSnow ? 0.45F : (this.snapshot.weatherMode == 2 ? 1.0F : 0.0F);
      this.wetness = this.snapshot.paused ? targetWet : this.wetness + (targetWet - this.wetness) * (1.0F - (float)Math.exp(-dt * 0.4F));
      float hour = this.snapshot.timeHours;
      this.night = Math.max(0.0F, Math.min(1.0F, (Math.abs(hour - 12.0F) - 5.0F) / 2.0F));
      float cloudy = this.snapshot.weatherMode == 0 ? 0.0F : (this.snapshot.weatherMode == 1 ? 0.11F : 0.2F);
      float golden = Math.max(0.0F, 1.0F - Math.abs(Math.abs(hour - 12.0F) - 5.0F) / 1.6F) * (1.0F - this.night * 0.55F);
      double angle = Math.PI * (hour - 6.0F) / 12.0;
      this.goldenNow = golden;
      float along = (float)Math.cos(angle) * 0.55F;
      this.sun.direction.set(-0.64F - 0.53F * along, -(0.42F + (float)Math.max(0.0, Math.sin(angle)) * 0.58F), -0.4F + 0.85F * along).nor();
      this.sky.set(0.73F, 0.81F, 0.82F, 1.0F).lerp(0.8F, 0.68F, 0.54F, 1.0F, golden * 0.45F).lerp(0.075F, 0.12F, 0.2F, 1.0F, this.night);
      if (cloudy > 0.0F) {
         this.sky.lerp(0.53F, 0.62F, 0.66F, 1.0F, cloudy * 1.8F);
      }

      if (nycSnow) {
         this.sky.lerp(0.68F, 0.73F, 0.78F, 1.0F, 0.45F * (1.0F - 0.5F * this.night));
      } else if (harmattanOn) {
         float harmattan = (this.snapshot.weatherMode == 1 ? 0.78F : 0.3F) * (1.0F - 0.65F * this.night);
         this.sky.lerp(0.8F, 0.69F, 0.54F, 1.0F, harmattan * 0.55F);
      }

      ColorAttribute fog = (ColorAttribute)this.environment.get(ColorAttribute.Fog);
      if (fog == null) {
         this.environment.set(new ColorAttribute(ColorAttribute.Fog, this.sky));
      } else {
         fog.color.set(this.sky);
      }

      if (this.scenicShaders.usingFallback()) {
         this.ambient.set(0.48F - cloudy * 0.55F, 0.53F - cloudy * 0.55F, 0.54F - cloudy * 0.45F, 1.0F).lerp(0.18F, 0.24F, 0.32F, 1.0F, this.night);
         ((ColorAttribute)this.environment.get(ColorAttribute.AmbientLight)).color.set(this.ambient);
         this.sun
            .color
            .set(0.72F - cloudy, 0.68F - cloudy, 0.57F - cloudy, 1.0F)
            .lerp(0.92F, 0.54F, 0.3F, 1.0F, golden * 0.55F)
            .lerp(0.22F, 0.3F, 0.43F, 1.0F, this.night);
         this.windowGlow.set(0.29F * this.night, 0.22F * this.night, 0.105F * this.night, 1.0F);
         this.headlight.intensity = this.night * 15.0F;
      } else {
         float overcast = this.snapshot.weatherMode == 0 ? 0.0F : (this.snapshot.weatherMode == 1 ? 0.62F : 0.84F);
         tint(this.sunLinear, 3.05F, 2.72F, 2.12F);
         blend(this.sunLinear, 3.9F, 2.25F, 1.0F, golden * 0.85F);
         float veil = 1.0F - overcast * 0.88F;
         this.sunLinear[0] = this.sunLinear[0] * veil;
         this.sunLinear[1] = this.sunLinear[1] * veil;
         this.sunLinear[2] = this.sunLinear[2] * veil;
         blend(this.sunLinear, 0.13F, 0.18F, 0.3F, this.night);
         float dull = 1.0F - 0.42F * this.wetness;
         tint(this.skyFill, 0.35F, 0.48F, 0.74F);
         blend(this.skyFill, 0.3F, 0.27F, 0.44F, golden * 0.8F);
         blend(this.skyFill, 1.0F * dull, 1.08F * dull, 1.16F * dull, overcast);
         blend(this.skyFill, 0.045F, 0.07F, 0.135F, this.night);
         tint(this.groundFill, 0.4F, 0.4F, 0.27F);
         blend(this.groundFill, 0.34F, 0.21F, 0.11F, golden * 0.8F);
         blend(this.groundFill, 0.34F * dull, 0.34F * dull, 0.3F * dull, overcast);
         blend(this.groundFill, 0.014F, 0.02F, 0.034F, this.night);
         tint(this.horizonEnv, 1.5F, 1.8F, 2.1F);
         blend(this.horizonEnv, 2.6F, 1.6F, 0.9F, golden * 0.8F);
         blend(this.horizonEnv, 1.7F, 1.8F, 1.9F, overcast);
         if (harmattanOn) {
            blend(this.horizonEnv, 2.2F, 1.7F, 1.15F, 0.35F);
         }

         blend(this.horizonEnv, 0.06F, 0.09F, 0.16F, this.night);
         tint(this.zenithEnv, 0.45F, 0.85F, 1.9F);
         blend(this.zenithEnv, 0.7F, 0.75F, 1.4F, golden * 0.8F);
         blend(this.zenithEnv, 1.5F, 1.6F, 1.7F, overcast);
         blend(this.zenithEnv, 0.02F, 0.035F, 0.08F, this.night);
         this.sun.color.r = this.sunLinear[0];
         this.sun.color.g = this.sunLinear[1];
         this.sun.color.b = this.sunLinear[2];
         this.windowGlow.set(1.0F * this.night, 0.74F * this.night, 0.36F * this.night, 1.0F);
         this.headlight.intensity = this.night * 46.0F;
         this.scenicShaders
            .setLighting(this.skyFill, this.groundFill, this.horizonEnv, this.zenithEnv, 0.4F + 0.45F * this.night * this.night, 2.4F + 0.3F * this.night);
      }

      if (this.expressway && !this.avenue && this.snapshot != null) {
         boolean lagosMomentsOn = this.flags.isEnabled(FlagSet.MOMENTS_LAGOS);
         this.upNepa.update(lagosMomentsOn, false, this.snapshot.batteryPercent, this.snapshot.charging, this.snapshot.paused ? 0.0F : dt);
         float nepaScale = this.upNepa.windowEmissiveScale();
         this.windowGlow.mul(nepaScale, nepaScale, nepaScale, 1.0F);
      }

      if (this.kit != null && this.snapshot != null && this.flags.isEnabled(FlagSet.CITY_LIVING_YEAR)) {
         java.time.LocalDate date = this.snapshot.epochDay >= 0
               ? java.time.LocalDate.ofEpochDay(this.snapshot.epochDay)
               : java.time.LocalDate.now();
         this.kit.setPhenology(StreetPhenology.forDate(this.simulation.profile().id, date));
      }

      if (this.snapshot != null && this.flags.isEnabled(FlagSet.CORNER_HOME)) {
         OwnerState owner = this.snapshot.ownerState;
         this.homeWindowState = HomeApartment.evaluate(
               this.homeAnchor,
               owner != null && owner.homeWindowEnabled(),
               Entitlements.hasFeature(Entitlements.Feature.CORNER, this.platform.grants()),
               this.snapshot.timeHours,
               this.snapshot.charging,
               this.flags
         );
      }

      this.illuminateWindows(this.windowMaterials);

      for (JourneyApplication.WorldTile tile : this.tiles.values()) {
         this.illuminateWindows(tile.windows);
      }

      if (this.scenicShaders.usingFallback()) {
         this.headlight.position.set(this.rx(this.simulation.lateral()), 1.1F, (float)(this.simulation.position() - this.origin) + 5.0F);
      } else {
         this.headlight.position.set(this.rx(this.simulation.lateral()), 2.6F, (float)(this.simulation.position() - this.origin) + 7.5F);
      }
      if (this.match == null) {
         this.roadBend.apply(this.headlight.position);
      }

      this.scenicShaders.setScene(this.simulation.time(), this.origin, this.wetness);
   }

   private void illuminateWindows(Array<Material> windows) {
      ArrayIterator var2 = windows.iterator();

      while (var2.hasNext()) {
         Material window = (Material)var2.next();
         ColorAttribute emission = (ColorAttribute)window.get(ColorAttribute.Emissive);
         emission.color.set(this.windowGlow);
      }
   }

   private void updateCamera(float dt) {
      boolean portrait = this.camera.viewportWidth < this.camera.viewportHeight;
      float factor = this.snapshot.cinematic ? (float)this.simulation.zoom() : 1.0F;
      float z = (float)(this.simulation.position() - this.origin);
      JourneySimulation.Service doing = this.simulation.service();
      boolean atKerb = doing == JourneySimulation.Service.KERB_STOP;
      boolean charging = doing == JourneySimulation.Service.REFUELLING;
      float targetX = this.rx(this.simulation.lateral()) + (charging ? 2.0F : (atKerb ? 1.2F : 0.0F));
      float look = charging
         ? 3.0F
         : (
            atKerb
               ? 3.5F
               : (
                  doing != JourneySimulation.Service.APPROACH && doing != JourneySimulation.Service.KERB_APPROACH
                     ? (this.simulation.waiting() ? 7.0F : 10.0F)
                     : 7.0F
               )
         );
      this.focusTarget.set(targetX, 1.25F, z + look);
      this.cameraTarget.set(targetX + (portrait ? 23 : 29) / factor, (portrait ? 32 : 28) / factor, z - (portrait ? 37 : 32) / factor);
      if (this.cut > 0.0F) {
         this.focusTarget.lerp(this.cutPoint, this.cut);
         this.cameraTarget.y = this.cameraTarget.y + this.cut * this.cutLift;
         this.cameraTarget.z = this.cameraTarget.z - this.cut * this.cutBack;
      }

      float turn = this.snapshot.cinematic && this.expressway ? this.venueTurn() : 0.0F;
      if (turn > 0.0F) {
         float sx = this.cameraTarget.x - targetX;
         float sz = this.cameraTarget.z - z;
         float angle = MathUtils.atan2(sx, -sz) - (float) (Math.PI * 2) * turn;
         float there = MathUtils.sin((float) Math.PI * turn);
         there *= there;
         float reach = (float)Math.hypot(sx, sz);
         reach += (25.0F - reach) * there;
         this.cameraTarget
            .set(targetX + MathUtils.sin(angle) * reach, this.cameraTarget.y + (13.0F - this.cameraTarget.y) * there, z - MathUtils.cos(angle) * reach);
         this.focusTarget
            .set(
               this.focusTarget.x + (targetX + 6.0F - this.focusTarget.x) * there,
               1.25F + 3.4F * there,
               this.focusTarget.z + (z - 5.0F - this.focusTarget.z) * there
            );
      }

      this.camera.fieldOfView = this.baseFov * (1.0F + this.cutWide * this.cut);
      this.camera.far = 240.0F + 150.0F * this.cut;
      float fogMul = this.isLagosHarmattan() && this.snapshot.weatherMode == 1 ? 0.78F : 1.0F;
      this.scenicShaders.setFog((90.0F + 45.0F * this.cut) * fogMul, (225.0F + 125.0F * this.cut) * fogMul);
      boolean close = this.goalCamera();
      if (close != this.goalWas) {
         this.firstCamera = true;
         this.goalWas = close;
      }

      if (this.flags.isEnabled(FlagSet.CAMERA_DIRECTOR)) {
         CameraInputs inputs = CameraInputs.fromPresentation(
               this.presentationState,
               (int)this.camera.viewportWidth,
               (int)this.camera.viewportHeight,
               dt,
               this.snapshot.cinematic,
               close
         );
         CameraPose pose = this.cameraDirector.update(inputs);
         float dx = this.cameraTarget.x - this.focusTarget.x;
         float dy = this.cameraTarget.y - this.focusTarget.y;
         float dz = this.cameraTarget.z - this.focusTarget.z;
         this.cameraTarget.set(
               this.focusTarget.x + dx * pose.distanceScale() + pose.panOffsetX(),
               this.focusTarget.y + dy * pose.distanceScale() + pose.heightOffsetY(),
               this.focusTarget.z + dz * pose.distanceScale()
         );
         this.focusTarget.x += pose.panOffsetX() * 0.45F;
         this.camera.fieldOfView *= pose.fovScale();
      }

      this.cameraTarget.y = this.cameraTarget.y + this.roadBend.shaderLift(0.0F, 0.0F, z);
      this.roadBend.applyBaked(this.cameraTarget);
      this.roadBend.applyBaked(this.focusTarget);
      if (!this.firstCamera && !this.snapshot.paused) {
         float blend = 1.0F - (float)Math.exp(-dt * 2.6F);
         this.camera.position.lerp(this.cameraTarget, blend);
         this.focus.lerp(this.focusTarget, blend);
      } else {
         this.camera.position.set(this.cameraTarget);
         this.focus.set(this.focusTarget);
         this.firstCamera = false;
      }

      this.camera.up.set(Vector3.Y);
      this.camera.lookAt(this.focus);
      this.camera.update();
      if (this.expressway) {
         this.camera.combined.mulLeft(this.mirror);
      }
   }

   private float venueTurn() {
      JourneySimulation.Service doing = this.simulation.service();
      double position = this.simulation.position();
      boolean fare = doing == JourneySimulation.Service.KERB_APPROACH || doing == JourneySimulation.Service.KERB_STOP;
      boolean charge = doing == JourneySimulation.Service.APPROACH || doing == JourneySimulation.Service.REFUELLING;
      double stop = fare ? this.simulation.fareStop() : (charge ? this.simulation.station() : Double.NaN);
      if (Double.isNaN(stop) || (fare ? !this.simulation.venueStop(stop) : this.simulation.venue(this.simulation.chunkAt(stop)) <= 0)) {
         if (Double.isNaN(this.venueAt)) {
            return 0.0F;
         } else {
            float u = MathUtils.clamp((float)(position - this.venueAt - 5.0) / 38.0F, 0.0F, 1.0F);
            if (!(u >= 1.0F)
               && !(position < this.venueAt - 1.0)
               && (doing == JourneySimulation.Service.DEPARTING || doing == JourneySimulation.Service.DRIVING || doing == JourneySimulation.Service.SEEKING)) {
               return 0.5F + 0.5F * u * u * (3.0F - 2.0F * u);
            } else {
               this.venueAt = Double.NaN;
               return 0.0F;
            }
         }
      } else {
         this.venueAt = stop;
         float u = MathUtils.clamp((float)(40.0 - (stop - position)) / 30.0F, 0.0F, 1.0F);
         return 0.5F * u * u * (3.0F - 2.0F * u);
      }
   }

   private boolean seen(Vector3 center, float radius) {
      return this.camera.frustum.sphereInFrustum(this.roadBend.apply(this.bentCenter.set(center)), radius);
   }

   public boolean isResumeZeroDeltaPending() {
      return this.resumeZeroDelta;
   }

   public float consumeFrameDelta(float rawSeconds) {
      if (this.resumeZeroDelta) {
         this.resumeZeroDelta = false;
         return 0.0F;
      } else if (!Float.isFinite(rawSeconds) || rawSeconds <= 0.0F) {
         return 0.0F;
      } else {
         return Math.min(rawSeconds, 0.1F);
      }
   }

   private float frameDelta(boolean android) {
      if (this.resumeZeroDelta) {
         this.resumeZeroDelta = false;
         if (android) {
            this.lastAndroidFrameNanos = System.nanoTime();
         }
         return 0.0F;
      } else if (!android) {
         return Math.min(Gdx.graphics.getDeltaTime(), 0.1F);
      } else {
         long now = System.nanoTime();
         if (this.lastAndroidFrameNanos != 0L) {
            long remaining = 28000000L - (now - this.lastAndroidFrameNanos);
            if (remaining > 0L) {
               try {
                  Thread.sleep(remaining / 1000000L, (int)(remaining % 1000000L));
               } catch (InterruptedException var7) {
                  Thread.currentThread().interrupt();
               }

               now = System.nanoTime();
            }
         }

         float dt = this.lastAndroidFrameNanos == 0L ? 0.033333335F : Math.min((float)(now - this.lastAndroidFrameNanos) * 1.0E-9F, 0.06F);
         this.lastAndroidFrameNanos = now;
         return dt;
      }
   }

   public void render() {
      if (this.created && !this.disposed) {
         boolean android = Gdx.app.getType() == ApplicationType.Android;
         this.snapshot = this.platform.snapshot();
         if (android && !this.snapshot.paused) {
            Gdx.graphics.setContinuousRendering(true);
         }

         float dt = this.frameDelta(android);
         this.lastFrameDt = dt;
         if (this.match != null) {
            this.renderMatch(dt, android);
         } else {
            if (this.expressway) {
               this.simulation.setTrafficDemand(TrafficSimulation.demandAt(this.snapshot.timeHours, this.snapshot.epochDay, this.simulation.profile().id));
            }

            this.simulation.setFares(this.snapshot.fares);
            this.marketNow = this.expressway && !this.avenue && this.snapshot.marketDay() && this.snapshot.timeHours > 6.5F && this.snapshot.timeHours < 19.5F;
            this.festiveNow = this.expressway && this.snapshot.festive();
            if (!this.snapshot.paused) {
               int heroModel = HeroFleet.resolveRenderableModel(this.snapshot.carModel, this.flags);
               this.simulation.advance(dt, this.snapshot.charging, this.snapshot.batteryPercent, heroModel);
               if (this.shouldCutSchemaV2Chapter()) {
                  this.cutToNextChapter();
               }
            }

            this.updateWorld();
            this.roadBend.set(this.simulation, (float)(this.simulation.position() - this.origin));
            this.goalCue();
            this.lighting(dt);
            if (this.goalTime() >= 0.0) {
               this.floodlight(this.night);
            }

            this.setPieces();
            this.updateCamera(dt);
            this.movingWorld();
            if (this.shadow != null) {
               this.shadowCenter.set(this.rx(this.simulation.lateral()), 0.0F, (float)(this.simulation.position() - this.origin) + 12.0F);
               this.roadBend.apply(this.shadowCenter);
               if (this.cut > 0.0F) {
                  this.shadowCenter.x = this.shadowCenter.x + (this.focus.x - this.shadowCenter.x) * this.cut;
                  this.shadowCenter.z = this.shadowCenter.z + (this.focus.z - this.shadowCenter.z) * this.cut;
               }

               this.shadow.begin(this.shadowCenter, Vector3.Z);
               Gdx.gl.glEnable(32823);
               Gdx.gl.glPolygonOffset(1.5F, 4.0F);
               this.depthBatch.begin(this.shadow.getCamera());

               for (JourneyApplication.WorldTile tile : this.tiles.values()) {
                  if (tile.chunk.end() > this.simulation.position() - 90.0 && tile.chunk.start < this.simulation.position() + 115.0) {
                     this.depthBatch.render(tile);
                     if (this.marketNow) {
                        this.depthBatch.render(tile.market);
                     }
                  }
               }

               this.depthBatch.render(this.moving);
               if (this.pedestrianBatch != null && this.pedestrianBatch.partCount() > 0) {
                  this.depthBatch.render(this.pedestrianBatch);
               }

               this.depthBatch.end();
               Gdx.gl.glDisable(32823);
               this.shadow.end();
            }

            Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
            Gdx.gl.glClearColor(this.sky.r, this.sky.g, this.sky.b, 1.0F);
            Gdx.gl.glClear(16640);
            this.overlays
               .sky(
                  this.camera,
                  this.sky,
                  this.towardSun.set(this.sun.direction).scl(-1.0F),
                  this.night,
                  this.goldenNow,
                  this.snapshot.timeHours,
                  this.snapshot.weatherMode,
                  this.simulation.time()
               );
            if (this.expressway) {
               Gdx.gl.glFrontFace(2304);
            }

            this.batch.begin(this.camera);

            for (JourneyApplication.WorldTile tilex : this.tiles.values()) {
               if (tilex.chunk.end() > this.simulation.position() - 250.0 && tilex.chunk.start < this.simulation.position() + 320.0) {
                  this.batch.render(tilex, this.environment);
                  if (this.marketNow) {
                     this.batch.render(tilex.market, this.environment);
                  }

                  if (this.festiveNow) {
                     this.batch.render(tilex.festive, this.environment);
                  }
               }
            }

            this.batch.render(this.moving, this.environment);
            if (this.pedestrianBatch != null && this.pedestrianBatch.partCount() > 0) {
               this.batch.render(this.pedestrianBatch, this.environment);
            }

            if (this.rain.size > 0) {
               this.batch.render(this.rain, this.environment);
            }

            this.batch.end();
            if (this.expressway) {
               Gdx.gl.glFrontFace(2305);
            }

            if (this.decals.size > 0 && this.decalBatch != null) {
               this.decalBatch.begin(this.camera);
               this.decalBatch.render(this.decals);
               this.decalBatch.end();
            }

            this.overlays.speech(this.camera, this.expressway, this.night);
            this.saveClock += dt;
            this.statusClock += dt;
            if (this.saveClock >= 15.0F) {
               this.checkpoint();
            }

            if (this.statusClock >= 1.0F) {
               this.platform.report(this.scenicShaders.usingFallback() ? this.simulation.status() + " · classic shading" : this.simulation.status());
               this.statusClock = 0.0F;
            }

            if (android && this.snapshot.paused) {
               this.checkpoint();
               Gdx.graphics.setContinuousRendering(false);
               this.lastAndroidFrameNanos = 0L;
            }
         }
      }
   }

   private double goalTime() {
      double t = this.simulation.time() - this.goalStart;
      return t >= 0.0 && t < 5.0 ? t : -1.0;
   }

   private void goalCue() {
      if (this.expressway && this.snapshot.scenic && !(this.goalTime() >= 0.0) && !(this.cutHold > 0.05F)) {
         double position = this.simulation.position();

         for (JourneySimulation.Chunk c : this.simulation.chunksNear(60.0, 140.0)) {
            if (this.stadium(c) && c.id != this.goalChunk) {
               double d = position - (c.start + this.stadiumZ(c));
               if (d > -36.0 && d < -8.0) {
                  this.goalChunk = c.id;
                  this.goalStart = this.simulation.time() - Double.parseDouble(System.getProperty("journey.goalAt", "0"));
                  this.goalAt = c.start + this.stadiumZ(c);
               }
            }
         }
      }
   }

   private static float gEase(float u) {
      u = MathUtils.clamp(u, 0.0F, 1.0F);
      return u * u * (3.0F - 2.0F * u);
   }

   private static float gMix(float a, float b, float u) {
      return a + (b - a) * u;
   }

   private static void gPlace(float t, float[] keys, float[] out) {
      int n = keys.length / 3;
      int i = 0;

      while (i < n - 2 && t > keys[(i + 1) * 3]) {
         i++;
      }

      float u = MathUtils.clamp((t - keys[i * 3]) / (keys[i * 3 + 3] - keys[i * 3]), 0.0F, 1.0F);
      out[0] = gMix(keys[i * 3 + 1], keys[i * 3 + 4], u);
      out[1] = gMix(keys[i * 3 + 2], keys[i * 3 + 5], u);
   }

   private void gActor(float t, float[] keys, float[] out, float facing) {
      gPlace(t - 0.12F, keys, this.gThen);
      gPlace(t + 0.12F, keys, this.gNow);
      float dx = this.gNow[0] - this.gThen[0];
      float dz = this.gNow[1] - this.gThen[1];
      float speed = (float)Math.hypot(dx, dz) / 0.24F;
      gPlace(t, keys, this.gNow);
      out[0] = this.gNow[0];
      out[1] = this.gNow[1];
      out[3] = speed;
      out[2] = speed > 0.6F ? MathUtils.atan2(dx, dz) * (180.0F / (float)Math.PI) : facing;
   }

   private void goalBall(float t) {
      if (t < 1.72F) {
         float u = (float)Math.pow(MathUtils.clamp(t / 1.62F, 0.0F, 1.0F), 0.9);
         this.gBall[0] = gMix(-6.4F, -2.25F, u);
         this.gBall[1] = 0.22F;
         this.gBall[2] = gMix(-15.4F, -24.45F, u);
      } else if (t < 2.2F) {
         float u = (t - 1.72F) / 0.48F;
         this.gBall[0] = gMix(-2.25F, 2.1F, u);
         this.gBall[1] = gMix(0.22F, 1.72F, u) + 0.25F * MathUtils.sin((float) Math.PI * u);
         this.gBall[2] = gMix(-24.45F, -34.45F, u);
      } else {
         float u = gEase((t - 2.2F) / 0.6F);
         this.gBall[0] = gMix(2.1F, 2.15F, u);
         this.gBall[1] = gMix(1.72F, 0.24F, u * u);
         this.gBall[2] = gMix(-34.45F, -35.25F, u);
      }
   }

   private void poseRun(float m, float phase, boolean armsUp) {
      float[] p = this.gPose;
      p[0] = 0.9F;
      p[1] = 0.2F * m;
      p[2] = 0.0F;
      p[3] = 0.0F;
      p[14] = 0.0F;
      p[15] = 0.02F;

      for (int k = 0; k < 2; k++) {
         float a = phase + k * (float) Math.PI;
         p[4 + k * 2] = 0.8F * m * MathUtils.sin(a);
         p[5 + k * 2] = m * (0.2F + 0.8F * (0.5F - 0.5F * MathUtils.sin(a + 0.9F))) + 0.08F;
         p[8 + k * 3] = armsUp ? 2.7F + 0.12F * MathUtils.sin(a) : -0.75F * m * MathUtils.sin(a);
         p[9 + k * 3] = armsUp ? 0.42F : 0.12F;
         p[10 + k * 3] = armsUp ? 0.2F : 0.35F + 0.75F * m;
      }
   }

   private void poseStand(float droop) {
      float[] p = this.gPose;
      p[0] = 0.9F;
      p[1] = 0.1F + 0.12F * droop;
      p[2] = 0.0F;
      p[3] = 0.0F;
      p[14] = 0.0F;
      p[15] = 0.07F;

      for (int k = 0; k < 2; k++) {
         p[4 + k * 2] = k == 0 ? 0.06F : -0.04F;
         p[5 + k * 2] = 0.1F;
         p[8 + k * 3] = 0.05F + 0.1F * droop;
         p[9 + k * 3] = 0.1F + 0.25F * droop;
         p[10 + k * 3] = 0.2F + 0.9F * droop;
      }
   }

   private void poseKick(float k) {
      float[] p = this.gPose;
      p[0] = 0.88F;
      p[1] = -0.08F;
      p[2] = 0.0F;
      p[3] = 0.0F;
      p[14] = 0.0F;
      p[15] = 0.03F;
      p[4] = -0.1F + 0.3F * k;
      p[5] = 0.22F;
      p[6] = k < 0.45F ? gMix(0.2F, -1.0F, gEase(k / 0.45F)) : gMix(-1.0F, 1.25F, gEase((k - 0.45F) / 0.3F));
      p[7] = k < 0.45F ? gMix(0.3F, 1.5F, gEase(k / 0.45F)) : gMix(1.5F, 0.05F, gEase((k - 0.45F) / 0.25F));
      p[8] = 0.7F;
      p[9] = 0.85F;
      p[10] = 0.4F;
      p[11] = -0.6F;
      p[12] = 0.75F;
      p[13] = 0.3F;
   }

   private void poseKeeper(float t) {
      float[] p = this.gPose;
      float v = MathUtils.clamp((t - 1.9F) / 0.6F, 0.0F, 1.0F);
      float e = gEase(v);
      float up = gEase((t - 3.5F) / 0.9F);
      p[0] = gMix(gMix(0.85F, 0.3F, e) + 0.3F * MathUtils.sin((float) Math.PI * v), 0.3F, up);
      p[1] = gMix(0.25F * (1.0F - e), -0.15F, up);
      p[2] = gMix(1.4F * e, 0.0F, up);
      p[3] = e * (1.0F - up);
      p[14] = 0.0F;
      p[15] = gMix(0.22F, 0.1F, e);
      float reach = gMix(gMix(0.5F, (float) Math.PI, gEase(v * 1.6F)), 0.9F, up);

      for (int k = 0; k < 2; k++) {
         p[4 + k * 2] = gMix(gMix(0.14F, k == 0 ? 0.3F : -0.25F, e), 1.9F, up);
         p[5 + k * 2] = gMix(gMix(0.55F, 0.3F, e), 1.5F, up);
         p[8 + k * 3] = reach;
         p[9 + k * 3] = gMix(gMix(0.9F, 0.15F, e), 0.3F, up);
         p[10 + k * 3] = gMix(gMix(0.6F, 0.05F, e), 0.7F, up);
      }
   }

   private void gSeg(String shape, String color, float ax, float ay, float az, float bx, float by, float bz, float width) {
      this.segment(
         this.moving, true, shape, color, this.hx(ax, az), this.humanBase + ay, this.hz(ax, az), this.hx(bx, bz), this.humanBase + by, this.hz(bx, bz), width
      );
   }

   private void athlete(float x, float z, float heading, String shirt, String shorts, String socks, String skin, String hair, boolean gloves) {
      float[] p = this.gPose;
      this.humanX = x;
      this.humanZ = z;
      this.humanBase = 0.12F + p[14];
      this.humanScale = 1.0F;
      this.aim(heading);
      float st = MathUtils.sin(p[2]);
      float ct = MathUtils.cos(p[2]);
      float sl = MathUtils.sin(p[1]);
      float cl = MathUtils.cos(p[1]);
      float ux = st;
      float uy = ct * cl;
      float uz = ct * sl;
      float w = p[3];
      float dx = -st * w;
      float dy = -uy * w - (1.0F - w);
      float dz = -uz * w;
      float dn = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
      dx /= dn;
      dy /= dn;
      dz /= dn;
      float rx = ct;
      float ry = -st;
      float py = p[0];
      float cx = st * 0.5F;
      float cy = py + uy * 0.5F;
      float cz = uz * 0.5F;

      for (int k = 0; k < 2; k++) {
         int side = k == 0 ? -1 : 1;
         float a = p[4 + k * 2];
         float kn = p[5 + k * 2];
         float splay = side * p[15];
         float hx0 = side * 0.1F * rx;
         float hy0 = py + side * 0.1F * ry;
         float tx = dx * MathUtils.cos(a) + rx * splay;
         float ty = dy * MathUtils.cos(a) + ry * splay;
         float tz = dz * MathUtils.cos(a) + MathUtils.sin(a);
         float kx = hx0 + tx * 0.44F;
         float ky = hy0 + ty * 0.44F;
         float kz = tz * 0.44F;
         float sx = dx * MathUtils.cos(a - kn) + rx * splay * 0.5F;
         float sy = dy * MathUtils.cos(a - kn) + ry * splay * 0.5F;
         float sz = dz * MathUtils.cos(a - kn) + MathUtils.sin(a - kn);
         float fx = kx + sx * 0.44F;
         float fy = ky + sy * 0.44F;
         float fz = kz + sz * 0.44F;
         this.gSeg("limb", skin, hx0, hy0, 0.0F, kx, ky, kz, 0.165F);
         this.gSeg("limb", shorts, hx0, hy0, 0.0F, hx0 + tx * 0.22F, hy0 + ty * 0.22F, tz * 0.22F, 0.2F);
         this.gSeg("limb", socks, kx, ky, kz, fx, fy, fz, 0.118F);
         this.humanPart("sphere", skin, kx, ky, kz, 0.12F, 0.12F, 0.12F);
         this.humanPart("shoe", "1c1c20", fx + sx * 0.03F, Math.max(fy, 0.045F - p[14]), fz + 0.07F * (1.0F - w), 0.1F, 0.085F, 0.26F);
      }

      this.gSeg("hips", shorts, -st * 0.12F, py - uy * 0.12F, -uz * 0.12F, st * 0.14F, py + uy * 0.14F, uz * 0.14F, 0.38F);
      this.gSeg("torso", shirt, st * 0.06F, py + uy * 0.06F, uz * 0.06F, cx + st * 0.05F, cy + uy * 0.05F, cz + uz * 0.05F, 0.44F);
      this.gSeg("limb", skin, cx, cy, cz, cx + st * 0.12F, cy + uy * 0.12F, cz + uz * 0.12F, 0.12F);
      float hx1 = cx + st * 0.22F;
      float hy1 = cy + uy * 0.22F;
      float hz1 = cz + uz * 0.22F + 0.012F;
      this.humanPart("head", skin, hx1, hy1, hz1, 0.19F, 0.245F, 0.215F);
      this.humanPart("hair", hair, hx1, hy1 + 0.01F, hz1 - 0.016F, 0.205F, 0.245F, 0.23F);

      for (int k = 0; k < 2; k++) {
         int side = k == 0 ? -1 : 1;
         float b = p[8 + k * 3];
         float ab = MathUtils.sin(p[9 + k * 3]) * side;
         float el = p[10 + k * 3];
         float sx = cx - ux * 0.07F + side * 0.21F * rx;
         float sy = cy - uy * 0.07F + side * 0.21F * ry;
         float sz = cz - uz * 0.07F;
         float ax = dx * MathUtils.cos(b) + rx * ab;
         float ay = dy * MathUtils.cos(b) + ry * ab;
         float az = dz * MathUtils.cos(b) + MathUtils.sin(b);
         float an = (float)Math.sqrt(ax * ax + ay * ay + az * az);
         ax /= an;
         ay /= an;
         az /= an;
         float ex = sx + ax * 0.27F;
         float ey = sy + ay * 0.27F;
         float ez = sz + az * 0.27F;
         float bx = dx * MathUtils.cos(b + el) + rx * ab * 0.5F;
         float by = dy * MathUtils.cos(b + el) + ry * ab * 0.5F;
         float bz = dz * MathUtils.cos(b + el) + MathUtils.sin(b + el);
         float bn = (float)Math.sqrt(bx * bx + by * by + bz * bz);
         bx /= bn;
         by /= bn;
         bz /= bn;
         float wx = ex + bx * 0.25F;
         float wy = ey + by * 0.25F;
         float wz = ez + bz * 0.25F;
         this.gSeg("limb", skin, sx, sy, sz, ex, ey, ez, 0.1F);
         this.gSeg("limb", shirt, sx, sy, sz, sx + ax * 0.14F, sy + ay * 0.14F, sz + az * 0.14F, 0.13F);
         this.gSeg("limb", skin, ex, ey, ez, wx, wy, wz, 0.085F);
         if (gloves) {
            this.humanPart("sphere", "f1efe8", wx + bx * 0.05F, wy + by * 0.05F, wz + bz * 0.05F, 0.14F, 0.16F, 0.12F);
         } else {
            this.humanPart("sphere", skin, wx + bx * 0.03F, wy + by * 0.03F, wz + bz * 0.03F, 0.075F, 0.1F, 0.07F);
         }
      }
   }

   private void goalScene(float t, float zc, float night) {
      this.goalBall(t);
      this.gActor(t, G_STRIKER, this.gS, 180.0F);
      this.gActor(t, G_MATE, this.gM, 180.0F);
      this.gActor(t, G_BACK_A, this.gA, 180.0F);
      this.gActor(t, G_BACK_B, this.gB, 200.0F);
      String red = "d6302c";
      String white = "f4f1e6";
      String blue = "2c5cbe";
      String gold = "f0c83c";
      float kick = (t - 1.39F) / 0.55F;
      if (kick > 0.0F && kick < 1.25F) {
         this.poseKick(Math.min(kick, 1.0F));
      } else if (t > 2.55F) {
         this.poseRun(1.0F, t * 10.5F, true);
         this.gPose[14] = 0.3F * Math.max(0.0F, MathUtils.sin((t - 2.9F) * 4.2F));
      } else if (t > 2.0F) {
         this.poseStand(0.0F);
      } else {
         this.poseRun(1.0F, t * 11.5F, false);
      }

      this.athlete(-68.0F + this.gS[0], zc + this.gS[1], this.gS[2], blue, gold, blue, SKINS[3], HAIR[0], false);
      this.poseRun(Math.min(1.0F, this.gM[3] / 5.0F), t * 11.0F + 1.3F, t > 2.6F);
      this.athlete(-68.0F + this.gM[0], zc + this.gM[1], this.gM[2], blue, gold, blue, SKINS[1], HAIR[2], false);
      if (this.gA[3] > 1.0F) {
         this.poseRun(Math.min(1.0F, this.gA[3] / 5.5F), t * 11.2F + 0.6F, false);
      } else {
         this.poseStand(gEase((t - 2.7F) / 1.2F));
      }

      this.athlete(-68.0F + this.gA[0], zc + this.gA[1], this.gA[3] > 1.0F ? this.gA[2] : 190.0F, red, white, red, SKINS[2], HAIR[1], false);
      if (this.gB[3] > 1.0F) {
         this.poseRun(Math.min(1.0F, this.gB[3] / 5.5F), t * 11.4F + 2.1F, false);
      } else {
         this.poseStand(gEase((t - 2.5F) / 1.4F));
      }

      this.athlete(-68.0F + this.gB[0], zc + this.gB[1], this.gB[3] > 1.0F ? this.gB[2] : 205.0F, red, white, red, SKINS[0], HAIR[3], false);
      this.poseKeeper(t);
      float kx = 0.2F + 0.5F * gEase(t / 1.7F) + 1.5F * gEase((t - 1.9F) / 0.6F);
      this.athlete(-68.0F + kx, zc - 34.0F + 0.9F, 0.0F, "3aa05a", "26221f", "3aa05a", SKINS[4], HAIR[4], true);

      for (int side = -1; side <= 1; side += 2) {
         for (int n = 0; n < FORMATION.length; n++) {
            if ((side >= 0 || n < 9) && (side <= 0 || n != 0 && n != 2 && n != 3)) {
               float fx = FORMATION[n][0] * 22.0F * 0.9F + this.gBall[0] * 0.25F + (float)Math.sin(t * 0.9 + n * 2.1 + side) * 0.5F;
               float fz = FORMATION[n][1] * 34.0F * side + this.gBall[2] * 0.3F + (float)Math.cos(t * 0.8 + n * 1.3 + side) * 0.6F;
               if (side > 0) {
                  fz = Math.max(fz, -21.0F);
               }

               if (n == 0) {
                  fz = 32.5F;
               }

               float jog = 0.35F + 0.2F * (float)Math.sin(n * 1.7 + side);
               this.poseRun(jog, t * 7.0F + n * 1.9F, side < 0 && t > 2.5F && n > 4);
               this.athlete(
                  -68.0F + fx,
                  zc + fz,
                  (float)Math.toDegrees(Math.atan2(this.gBall[0] - fx, this.gBall[2] - fz)),
                  n == 0 ? "e07a2e" : (side > 0 ? red : blue),
                  n == 0 ? "26221f" : (side > 0 ? white : gold),
                  n == 0 ? "e07a2e" : (side > 0 ? red : blue),
                  SKINS[Math.floorMod(n * 3 + side + 2, SKINS.length)],
                  HAIR[Math.floorMod(n + side, HAIR.length)],
                  n == 0
               );
            }
         }
      }

      this.poseRun(t < 2.3F ? 0.6F : 0.15F, t * 9.0F, false);
      if (t > 2.6F) {
         this.gPose[8] = 1.5F;
         this.gPose[10] = 0.05F;
      }

      this.athlete(-76.5F + t * 0.5F, zc - 17.5F - Math.min(t, 2.3F) * 1.2F, 165.0F, "1b1d20", "1b1d20", "1b1d20", SKINS[2], HAIR[0], false);
      this.put(this.moving, true, "sphere", "f6f6f2", -68.0F + this.gBall[0], this.gBall[1] + 0.1F, zc + this.gBall[2], 0.4F, 0.4F, 0.4F, 0.0F, 0.0F, false);
      if (t > 2.25F) {
         this.overlays.say(this.camera, "goal", this.goalChunk, -99.0F, 7.5F, zc - 20.0F, t - 2.25F, 2.7F);
         this.overlays.say(this.camera, "goal", this.goalChunk + 1, -74.0F, 5.5F, zc - 34.0F - 9.0F, t - 2.6F, 2.4F);
      }

      if (night > 0.15F) {
         for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b += 2) {
               this.overlays.pool(-68.0F + a * 15, 0.2F, zc + b * 18, 44.0F, 0.86F, 1.0F, 0.82F, 0.12F * night);
            }
         }
      }

      this.visiblePlayers = 23;
   }

   private boolean goalCamera() {
      double time = this.goalTime();
      if (time < 0.0) {
         return false;
      } else {
         float t = (float)time;
         float zc = (float)(this.goalAt - this.origin);
         this.goalBall(t);
         this.gActor(t, G_STRIKER, this.gS, 180.0F);
         boolean tall = this.camera.viewportWidth < this.camera.viewportHeight;
         float u = gEase((t - 2.3F) / 0.9F);
         float fx = gMix(this.gBall[0] * 0.5F, this.gS[0] * 0.6F, u);
         float fz = gMix(Math.max(this.gBall[2], -30.0F) * 0.5F - 10.0F, this.gS[1] * 0.5F - 11.5F, u);
         this.cameraTarget.set(-68.0F + fx * 0.35F, tall ? 25.0F : 19.0F, zc - 34.0F - (tall ? 27 : 21));
         this.focusTarget.set(-68.0F + fx, 0.8F, zc + fz);
         this.camera.fieldOfView = this.baseFov;
         return true;
      }
   }

   private void floodlight(float amount) {
      if (!(amount <= 0.0F)) {
         this.sun.direction.lerp(this.matchFloodlight, amount).nor();
         if (this.scenicShaders.usingFallback()) {
            this.sun.color.lerp(0.8F, 0.8F, 0.76F, 1.0F, amount);
            ((ColorAttribute)this.environment.get(ColorAttribute.AmbientLight)).color.lerp(0.4F, 0.42F, 0.47F, 1.0F, amount);
         } else {
            this.sun.color.r = this.sun.color.r + (2.25F - this.sun.color.r) * amount;
            this.sun.color.g = this.sun.color.g + (2.2F - this.sun.color.g) * amount;
            this.sun.color.b = this.sun.color.b + (2.05F - this.sun.color.b) * amount;
            blend(this.skyFill, 0.2F, 0.22F, 0.27F, amount * 0.8F);
            blend(this.groundFill, 0.07F, 0.08F, 0.07F, amount * 0.8F);
            this.scenicShaders
               .setLighting(
                  this.skyFill,
                  this.groundFill,
                  this.horizonEnv,
                  this.zenithEnv,
                  0.4F + 0.45F * this.night * this.night - 0.37F * amount * this.night,
                  2.4F + 0.3F * this.night
               );
         }
      }
   }

   private void loadMatchSheet() {
      JsonValue data = new JsonReader().parse(Gdx.files.internal("match/match.json"));

      for (JsonValue cell = data.get("cells").child; cell != null; cell = cell.next) {
         this.matchCells.put(cell.name, cell.asIntArray());
      }

      this.matchAtlas = new Texture(Gdx.files.internal("match/match.png"), true);
      this.matchAtlas.setFilter(TextureFilter.MipMapLinearLinear, TextureFilter.Linear);
      this.matchMaterial = new Material(
         new Attribute[]{
            ColorAttribute.createDiffuse(1.0F, 1.0F, 1.0F, 1.0F),
            TextureAttribute.createDiffuse(this.matchAtlas),
            ColorAttribute.createSpecular(0.05F, 0.05F, 0.05F, 1.0F),
            FloatAttribute.createShininess(20.0F),
            ColorAttribute.createEmissive(0.36F, 0.34F, 0.28F, 1.0F)
         }
      );
   }

   private static float glyphShare(String cell) {
      return cell.length() == 2 && cell.charAt(0) == 'd' ? 0.64F : (!cell.equals("colon") && !cell.equals("tick") ? 1.0F : 0.34F);
   }

   private Model glyphModel(String cell) {
      int[] c = this.matchCells.get(cell);
      if (c == null) {
         c = this.matchCells.get("board");
      }

      float pad = 0.0029296875F;
      float u0 = c[0] * 0.125F + pad;
      float u1 = (c[0] + c[2]) * 0.125F - pad;
      float v0 = c[1] * 0.125F + pad;
      float v1 = (c[1] + 1) * 0.125F - pad;
      float mid = (u0 + u1) * 0.5F;
      float half = (u1 - u0) * 0.5F * glyphShare(cell);
      u0 = mid - half;
      u1 = mid + half;
      MeshBuilder g = new MeshBuilder();
      g.begin(25L, 4);
      g.setUVRange(u0, v0, u1, v1);
      g.rect(
         this.q00.set(-0.5F, -0.5F, 0.0F),
         this.q10.set(0.5F, -0.5F, 0.0F),
         this.q11.set(0.5F, 0.5F, 0.0F),
         this.q01.set(-0.5F, 0.5F, 0.0F),
         this.qNormal.set(0.0F, 0.0F, 1.0F)
      );
      Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, g.getNumVertices(), g.getNumIndices(), g.getAttributes());
      g.end(mesh);
      this.builder.begin();
      this.builder.part("glyph", mesh, 4, this.matchMaterial);
      return this.builder.end();
   }

   private void glyph(String cell, float x, float y, float z, float w, float h, float yaw) {
      this.put(this.moving, true, "glyph:" + cell, "ffffff", x, y, z, w, h, 1.0F, yaw, 0.0F, false);
   }

   private void board(float x, float z, boolean facesX) {
      this.boardX = x;
      this.boardZ = z;
      this.boardDX = facesX ? 0.0F : -1.0F;
      this.boardDZ = facesX ? -1.0F : 0.0F;
      this.boardYaw = facesX ? 90.0F : 180.0F;
   }

   private float boardPiece(String cell, float s, float y, float w, float h) {
      float m = s + w * 0.5F;
      this.glyph(cell, this.boardX + this.boardDX * m, y, this.boardZ + this.boardDZ * m, w * 0.96F, h, this.boardYaw);
      return s + w;
   }

   private float boardNumber(String text, float s, float y, float h) {
      for (int k = 0; k < text.length(); k++) {
         s = this.boardPiece("d" + text.charAt(k), s, y, h * 0.64F, h);
      }

      return s;
   }

   private void soccerBoard(float y, float h, float y2, float h2) {
      int phase = this.match.phase();
      double age = this.match.eventAge();
      String a = Integer.toString(this.match.score(0));
      String b = Integer.toString(this.match.score(1));
      this.boardPiece("side_" + this.match.side(0), -2.9F * h, y, h * 2.0F, h);
      this.boardNumber(a, -0.17F * h - a.length() * h * 0.64F, y, h);
      this.boardPiece("colon", -0.17F * h, y, h * 0.34F, h);
      this.boardNumber(b, 0.17F * h, y, h);
      this.boardPiece("side_" + this.match.side(1), 0.9F * h, y, h * 2.0F, h);
      if (phase == 4) {
         this.boardPiece("half_time", -h2, y2, h2 * 2.0F, h2);
      } else if (phase == 5) {
         this.boardPiece("full_time", -h2, y2, h2 * 2.0F, h2);
      } else if (phase == 6) {
         this.boardPiece("break", -h2, y2, h2 * 2.0F, h2);
      } else if (phase == 3) {
         if (age % 1.0 < 0.7) {
            this.boardPiece("goal", -h2, y2, h2 * 2.0F, h2);
         }
      } else {
         String minute = Integer.toString(this.match.minute());
         float wide = minute.length() * h2 * 0.64F + h2 * 0.34F;
         this.boardPiece("tick", this.boardNumber(minute, -wide * 0.5F, y2, h2), y2, h2 * 0.34F, h2);
      }
   }

   private void buildMatch() {
      this.world.clear();
      this.buildingTrees.clear();
      boolean soccer = this.match.kind == 0;
      float cx = soccer ? -68.0F : 0.0F;
      long seed = this.simulation.profile().seed;
      this.surfaceBox("grass", this.simulation.profile().grassColor, cx, -0.6F, 0.0F, 760.0F, 1.1F, 760.0F);
      if (soccer) {
         this.stadiumAt(0.0F, seed, 0);
         this.box("0e1014", -68.0F, 14.2F, 50.07F, 16.0F, 8.0F, 0.05F);
         float mx = -102.5F;
         this.box("0e1014", mx, 13.2F, 0.0F, 0.3F, 6.4F, 13.6F);

         for (int e = -1; e <= 1; e += 2) {
            this.box("8a9096", mx - 0.1F, 10.0F, e * 5.6F, 0.4F, 3.2F, 0.4F);
         }

         for (int k = 0; k < 70; k++) {
            double a = JourneySimulation.noise(seed + k * 31) * Math.PI * 2.0;
            double r = 78.0 + JourneySimulation.noise(seed + k * 57) * 70.0;
            float x = -68.0F + (float)(Math.sin(a) * r * 0.85);
            float z = (float)(Math.cos(a) * r);
            if ((!(x > -34.0F) || !(Math.abs(z) < 70.0F)) && (!(z < -58.0F) || !(Math.abs(x - -68.0F) < 46.0F)) && (!(x > -36.0F) || !(Math.abs(z) < 60.0F))) {
               this.tree(x, z, 0.8F + (float)JourneySimulation.noise(seed + k * 7) * 0.5F, k % 4 == 0, seed + k * 13);
            }
         }

         for (int kx = 0; kx < 7; kx++) {
            this.houseFacing(-120.0F + kx * 17, 96 + kx % 2 * 9, 9.0F, 5.5F + kx % 3, 8.0F, kx, 180.0F);
         }
      } else {
         this.courtAt(seed);
      }

      this.matchCache = new ModelCache(new Sorter(), new JourneyApplication.ManagedMeshPool());
      this.matchCache.begin();
      ArrayIterator var13 = this.world.iterator();

      while (var13.hasNext()) {
         ModelInstance each = (ModelInstance)var13.next();
         this.matchCache.add(each);
      }

      this.matchCache.end();
      this.matchScratch.clear();
      this.matchCache.getRenderables(this.matchScratch, null);
      var13 = this.matchScratch.iterator();

      while (var13.hasNext()) {
         Renderable renderable = (Renderable)var13.next();
         if ("journey-window".equals(renderable.material.id) && !this.matchWindows.contains(renderable.material, true)) {
            this.matchWindows.add(renderable.material);
         }
      }

      this.matchScratch.clear();
      this.matchTrees.clear();
      this.matchTrees.addAll(this.buildingTrees);
      this.world.clear();
      this.buildingTrees.clear();
      this.cacheBuilds++;
   }

   private void courtAt(long seed) {
      float hw = 4.115F;
      float hl = 11.885F;
      float sv = 6.4F;
      float dw = 5.485F;
      float post = 6.4F;
      String line = "f2f2ee";
      String metal = "8a9096";
      this.surfaceBox("paving", "b9b39c", 0.0F, 0.02F, 0.0F, 70.0F, 0.1F, 84.0F);
      this.box("3f7f5c", 0.0F, 0.05F, 0.0F, 23.0F, 0.1F, 40.0F);
      this.box("2c5fa6", 0.0F, 0.07F, 0.0F, dw * 2.0F, 0.1F, hl * 2.0F);
      float y = 0.125F;
      float t = 0.09F;

      for (int e = -1; e <= 1; e += 2) {
         this.box(line, 0.0F, y, e * hl, dw * 2.0F + t, 0.012F, t * 1.4F);
         this.box(line, e * dw, y, 0.0F, t, 0.012F, hl * 2.0F);
         this.box(line, e * hw, y, 0.0F, t, 0.012F, hl * 2.0F);
         this.box(line, 0.0F, y, e * sv, hw * 2.0F, 0.012F, t);
         this.box(line, 0.0F, y, e * (hl - 0.2F), t, 0.012F, 0.4F);
      }

      this.box(line, 0.0F, y, 0.0F, t, 0.012F, sv * 2.0F);

      for (int e = -1; e <= 1; e += 2) {
         this.put(this.world, false, "cylinder", "e8e8e4", e * post, 0.62F, 0.0F, 0.1F, 1.1F, 0.1F, 0.0F, 0.0F, false);
      }

      this.box("f4f4f0", 0.0F, 1.0F, 0.0F, post * 2.0F, 0.07F, 0.03F);

      for (int k = 0; k < 7; k++) {
         this.box("23272c", 0.0F, 0.17F + k * 0.12F, 0.0F, post * 2.0F, 0.014F, 0.014F);
      }

      for (float x = -post + 0.14F; x < post; x += 0.14F) {
         this.box("23272c", x, 0.56F, 0.0F, 0.014F, 0.86F, 0.014F);
      }

      this.box("f4f4f0", 0.0F, 0.56F, 0.0F, 0.06F, 0.9F, 0.035F);
      float ux = -7.4F;

      for (int a = -1; a <= 1; a += 2) {
         for (int b = -1; b <= 1; b += 2) {
            this.box(metal, ux + a * 0.36F, 1.0F, b * 0.36F, 0.06F, 1.9F, 0.06F);
         }
      }

      for (int k = 1; k <= 3; k++) {
         this.box(metal, ux, k * 0.47F, -0.36F, 0.72F, 0.05F, 0.05F);
      }

      this.box("2f6b4f", ux, 1.95F, 0.0F, 0.92F, 0.08F, 0.92F);
      this.box("2f6b4f", ux - 0.44F, 2.42F, 0.0F, 0.07F, 0.9F, 0.92F);
      this.box("26323f", ux + 0.14F, 2.07F, 0.0F, 0.5F, 0.17F, 0.42F);
      this.box("f1efe8", ux - 0.06F, 2.43F, 0.0F, 0.32F, 0.58F, 0.44F);
      this.put(this.world, false, "sphere", "b9815f", ux - 0.02F, 2.88F, 0.0F, 0.26F, 0.28F, 0.26F, 0.0F, 0.0F, false);
      float bx = -8.900001F;

      for (int e = -1; e <= 1; e += 2) {
         float bz = e * 2.8F;
         this.box("e8e6de", bx, 0.48F, bz, 0.5F, 0.08F, 1.7F);
         this.box(metal, bx, 0.3F, bz - 0.7F, 0.4F, 0.36F, 0.06F);
         this.box(metal, bx, 0.3F, bz + 0.7F, 0.4F, 0.36F, 0.06F);
         this.box(e < 0 ? "d04a3a" : "2f5fa8", bx - 0.05F, 0.3F, bz + e * 1.25F, 0.42F, 0.36F, 0.75F);
         this.box(metal, bx - 0.55F, 1.35F, bz, 0.05F, 2.5F, 0.05F);
         this.put(this.world, false, "cone", "e9c84a", bx - 0.55F, 2.72F, bz, 2.5F, 0.5F, 2.5F, 0.0F, 0.0F, false);
      }

      MeshBuilder g = this.lm(0.0F, 0.0F);
      this.lmWall(g, "hoarding", -11.5F, 0.1F, 20.0F, 0.0F, -1.0F, 40.0F, 1.0F, 5.0F, 1.0F);
      this.lmWall(g, "hoarding", 11.5F, 0.1F, -20.0F, 0.0F, 1.0F, 40.0F, 1.0F, 5.0F, 1.0F);
      this.lmWall(g, "hoarding", 11.5F, 0.1F, 20.0F, -1.0F, 0.0F, 23.0F, 1.0F, 5.75F, 1.0F);
      this.lmWall(g, "hoarding", -11.5F, 0.1F, -20.0F, 1.0F, 0.0F, 23.0F, 1.0F, 5.75F, 1.0F);
      float sy = 1.3F;
      this.lmWall(g, "concrete", -12.2F, 0.0F, 20.0F, 0.0F, -1.0F, 40.0F, sy, 5.0F, sy);
      this.lmSlope(g, "crowd_mixed", -12.2F, sy, 20.0F, 0.0F, 0.0F, -40.0F, -9.5F, 7.8F, 0.0F, 6, 2);
      this.lmWall(g, "concrete", 12.2F, 0.0F, -20.0F, 0.0F, 1.0F, 40.0F, sy, 5.0F, sy);
      this.lmSlope(g, "crowd_home", 12.2F, sy, -20.0F, 0.0F, 0.0F, 40.0F, 9.5F, 7.8F, 0.0F, 6, 2);
      this.lmWall(g, "concrete", 11.5F, 0.0F, 20.7F, -1.0F, 0.0F, 23.0F, sy, 5.75F, sy);
      this.lmSlope(g, "crowd_away", 11.5F, sy, 20.7F, -23.0F, 0.0F, 0.0F, 0.0F, 7.8F, 9.5F, 4, 2);
      this.lmWall(g, "concrete", -11.5F, 0.0F, -20.7F, 1.0F, 0.0F, 23.0F, sy, 5.75F, sy);
      this.lmSlope(g, "crowd_mixed", -11.5F, sy, -20.7F, 23.0F, 0.0F, 0.0F, 0.0F, 3.0F, -8.0F, 4, 2);
      this.lmWall(g, "concrete", -21.7F, 0.0F, -20.0F, 0.0F, 1.0F, 40.0F, 9.1F, 5.0F, 4.55F);
      this.lmWall(g, "concrete", 21.7F, 0.0F, 20.0F, 0.0F, -1.0F, 40.0F, 9.1F, 5.0F, 4.55F);
      this.lmWall(g, "concrete", -11.5F, 0.0F, 30.2F, 1.0F, 0.0F, 23.0F, 9.1F, 5.75F, 4.55F);
      this.lmWall(g, "concrete", 11.5F, 0.0F, -28.7F, -1.0F, 0.0F, 23.0F, 4.3F, 5.75F, 2.15F);

      for (int e = -1; e <= 1; e += 2) {
         this.lmBlock(g, "glass_green", e * 16.95F, 25.1F, 9.5F, 10.2F, 0.0F, 9.1F, 2.4F, 2.3F, 15);
         this.lmBox(g, "roof_white", e * 16.95F, 9.3F, 25.1F, 10.1F, 0.4F, 10.8F);
         this.lmBox(g, "concrete", e * 16.95F, 2.15F, -24.4F, 9.5F, 4.3F, 8.6F);
      }

      this.lmEnd(g, 0.0F, 0.0F);
      this.box("0e1014", 0.0F, 12.2F, 30.6F, 12.8F, 5.0F, 0.4F);
      this.box("0e1014", 0.0F, 15.6F, 30.6F, 3.9F, 1.8F, 0.4F);

      for (int e = -1; e <= 1; e += 2) {
         this.box(metal, e * 5, 5.2F, 30.75F, 0.5F, 10.4F, 0.5F);
      }

      for (int a = -1; a <= 1; a += 2) {
         for (int b = -1; b <= 1; b += 2) {
            float fx = a * 25;
            float fz = b * 31;
            float turn = (float)Math.toDegrees(Math.atan2(-fx, -fz));
            this.box(metal, fx, 11.0F, fz, 0.45F, 22.0F, 0.45F);
            this.box("5d6264", fx, 0.5F, fz, 1.3F, 1.0F, 1.3F);
            this.put(this.world, false, "box", "2b2e33", fx, 22.6F, fz, 4.2F, 2.5F, 0.4F, turn, 0.0F, false);

            for (int i = -1; i <= 1; i++) {
               for (int j = 0; j <= 1; j++) {
                  this.put(
                     this.world,
                     false,
                     "sphere",
                     "fff6d8",
                     fx + MathUtils.cosDeg(turn) * i * 1.1F + MathUtils.sinDeg(turn) * 0.25F,
                     22.1F + j * 0.95F,
                     fz - MathUtils.sinDeg(turn) * i * 1.1F + MathUtils.cosDeg(turn) * 0.25F,
                     0.7F,
                     0.7F,
                     0.3F,
                     turn,
                     0.0F,
                     true
                  );
               }
            }
         }
      }

      for (int k = 0; k < 46; k++) {
         double a = JourneySimulation.noise(seed + k * 31) * Math.PI * 2.0;
         double r = 44.0 + JourneySimulation.noise(seed + k * 57) * 46.0;
         float x = (float)(Math.sin(a) * r);
         float z = (float)(Math.cos(a) * r);
         if ((!(z < -28.0F) || !(Math.abs(x) < 28.0F)) && (!(x > 24.0F) || !(Math.abs(z) < 26.0F)) && (!(Math.abs(x) < 37.0F) || !(Math.abs(z) < 44.0F))) {
            this.tree(x, z, 0.8F + (float)JourneySimulation.noise(seed + k * 7) * 0.5F, k % 3 == 0, seed + k * 13);
         }
      }

      for (int kx = 0; kx < 5; kx++) {
         this.houseFacing(-34 + kx * 17, 66 + kx % 2 * 8, 9.0F, 5.5F + kx % 3, 8.0F, kx + 2, 180.0F);
      }
   }

   private void matchTreesSway() {
      double time = this.match.time();

      for (JourneyApplication.TreeVisual tree : this.matchTrees) {
         float scale = tree.scale;
         this.cullCenter.set(tree.x, 3.8F * scale, tree.z);
         if (this.camera.frustum.sphereInFrustum(this.cullCenter, 6.5F * scale)) {
            double phase = JourneySimulation.noise(tree.seed + 49L) * Math.PI * 2.0;
            float bend = (float)(Math.sin(time * 0.79 + phase) + 0.38 * Math.sin(time * 1.37 + phase * 0.73)) * (1.35F + this.wetness * 1.1F);
            float lean = (float)Math.sin(time * 0.43 + phase * 1.6) * (0.6F + this.wetness * 0.35F);
            ModelInstance crown = this.instance(tree.pine ? "spruce" : "crown" + Math.floorMod(tree.seed, 4), tree.color, false, true);
            crown.transform
               .setToTranslation(tree.x, 2.1F * scale, tree.z)
               .rotate(Vector3.Z, bend)
               .rotate(Vector3.X, lean)
               .translate(0.0F, (tree.pine ? 2.0F : 1.6F) * scale, 0.0F)
               .rotate(Vector3.Y, (float)(tree.seed % 360L))
               .scale((tree.pine ? 3.7F : 4.9F) * scale, (tree.pine ? 6.0F : 4.2F) * scale, (tree.pine ? 3.7F : 4.6F) * scale);
            this.moving.add(crown);
         }
      }
   }

   private void soccerLife() {
      double t = this.match.time();
      int phase = this.match.phase();

      for (int team = 0; team < 2; team++) {
         int side = this.match.side(team);

         for (MatchSimulation.Player p : this.match.teams[team]) {
            String shirt = p.n == 0 ? (team == 0 ? "e07a2e" : "7a3fa0") : SIDE_SHIRT[side];
            String shorts = p.n == 0 ? "26221f" : SIDE_SHORTS[side];
            this.player(
               -68.0F + (float)p.x,
               (float)p.z,
               (float)p.heading,
               (float)p.speed(),
               shirt,
               shorts,
               SKINS[Math.floorMod(p.n * 3 + team * 2 + side, SKINS.length)],
               t * 9.0 + p.n * 1.7 + team
            );
            this.visibleMatchPlayers++;
         }
      }

      MatchSimulation.Player ref = this.match.referee;
      this.player(-68.0F + (float)ref.x, (float)ref.z, (float)ref.heading, (float)ref.speed(), "1b1d20", "1b1d20", SKINS[2], t * 9.0);
      this.put(
         this.moving,
         true,
         "sphere",
         "f6f6f2",
         -68.0F + (float)this.match.ballX,
         (float)this.match.ballY + 0.1F,
         (float)this.match.ballZ,
         0.4F,
         0.4F,
         0.4F,
         0.0F,
         0.0F,
         false
      );
      this.board(-68.0F, 50.02F, false);
      this.soccerBoard(15.9F, 2.5F, 12.4F, 2.2F);
      this.board(-102.31F, 0.0F, true);
      this.soccerBoard(14.4F, 2.2F, 11.7F, 1.8F);
      double age = this.match.eventAge();
      int what = this.match.event();
      long turn = this.match.events();
      if (what == 1 && age < 4.5) {
         int end = this.match.eventZ() > 0.0 ? 1 : -1;
         this.overlays.say(this.camera, "goal", (int)turn, -100.0F, 9.0F, end * 12, (float)age, 4.5F);
         this.overlays.say(this.camera, "goal", (int)turn + 1, -60.0F, 5.5F, end * 43.0F, (float)age - 0.4F, 4.1F);
         this.overlays.say(this.camera, "goal", (int)turn + 2, -102.0F, 10.0F, end * -14, (float)age - 0.9F, 3.6F);
      } else if (what == 2 && age < 2.6) {
         this.overlays
            .say(
               this.camera,
               "save",
               (int)turn,
               -68.0F + (float)this.match.eventX() * 0.5F - 6.0F,
               5.0F,
               (this.match.eventZ() > 0.0 ? 1 : -1) * 43.0F,
               (float)age,
               2.6F
            );
      } else if ((what == 3 || what == 4 || what == 5 || what == 15) && age < 3.0) {
         this.overlays
            .say(this.camera, "whistle", what == 3 ? 0 : (what == 4 ? 1 : (what == 5 ? 2 : 3)), -68.0F + (float)ref.x, 2.4F, (float)ref.z, (float)age, 3.0F);
      }

      double beat = t / 6.5;
      int count = (int)Math.floor(beat);
      if (phase == 1 && JourneySimulation.noise(count * 31L + 7L) < 0.55) {
         this.overlays
            .say(
               this.camera,
               "crowd",
               count,
               -101.0F,
               9.5F,
               (float)(JourneySimulation.noise(count * 17L + 3L) - 0.5) * 50.0F,
               (float)((beat - count) * 6.5),
               3.2F
            );
      }

      if (this.night > 0.15F) {
         for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j += 2) {
               this.overlays.pool(-68.0F + i * 15, 0.2F, j * 18, 44.0F, 0.86F, 1.0F, 0.82F, 0.12F * this.night);
            }
         }
      }
   }

   private void racketPlayer(
      float x, float z, float heading, float speed, String shirt, String shorts, String skin, double phase, float swing, int side, float lift
   ) {
      this.humanX = x;
      this.humanZ = z;
      this.humanBase = 0.12F;
      this.humanScale = 1.0F;
      this.aim(heading);
      float stride = (float)Math.sin(phase) * 0.42F * Math.min(1.0F, speed / 3.5F);
      this.humanLimb(skin, -0.1F, 0.86F, 0.0F, -0.1F, 0.1F, stride * 0.8F, 0.13F);
      this.humanLimb(skin, 0.1F, 0.86F, 0.0F, 0.1F, 0.1F, -stride * 0.8F, 0.13F);
      this.humanPart("box", shorts, 0.0F, 0.9F, 0.0F, 0.36F, 0.26F, 0.24F);
      this.humanPart("box", shirt, 0.0F, 1.27F, 0.0F, 0.42F, 0.52F, 0.25F);
      this.humanLimb(skin, -side * 0.26F, 1.46F, 0.0F, -side * 0.34F, 1.02F, 0.12F - stride * 0.4F, 0.1F);
      this.humanPart("sphere", skin, 0.0F, 1.68F, 0.0F, 0.24F, 0.26F, 0.24F);
      float sx = side * 0.26F;
      float sy = 1.46F;
      float hx;
      float hy;
      float hz;
      float tx;
      float ty;
      float tz;
      if (lift > 0.0F) {
         hx = side * 0.3F;
         hy = sy + 0.5F * lift;
         hz = 0.05F + 0.25F * lift;
         tx = hx;
         ty = hy + 0.62F;
         tz = hz + 0.12F;
      } else if (swing < 1.0F) {
         float u = swing * swing * (3.0F - 2.0F * swing);
         float a = -1.9F + 3.3F * u;
         float c = MathUtils.cos(a);
         float s = MathUtils.sin(a);
         hx = sx + side * 0.56F * c;
         hy = 1.18F + 0.16F * s;
         hz = 0.56F * s;
         tx = sx + side * 1.18F * c;
         ty = 1.22F + 0.34F * s;
         tz = 1.18F * s;
      } else {
         hx = side * 0.38F;
         hy = 1.04F;
         hz = 0.3F;
         tx = side * 0.2F;
         ty = 1.42F;
         tz = 0.78F;
      }

      this.humanLimb(skin, sx, sy, 0.0F, hx, hy, hz, 0.1F);
      this.humanLimb("2a2a2e", hx, hy, hz, hx + (tx - hx) * 0.5F, hy + (ty - hy) * 0.5F, hz + (tz - hz) * 0.5F, 0.05F);
      this.humanPart("sphere", "e6e8ea", hx + (tx - hx) * 0.78F, hy + (ty - hy) * 0.78F, hz + (tz - hz) * 0.78F, 0.3F, 0.34F, 0.06F);
   }

   private void tennisLife() {
      double t = this.match.time();
      int phase = this.match.tennisPhase();
      int server = this.match.server();

      for (int i = 0; i < 2; i++) {
         MatchSimulation.Player p = this.match.players[i];
         int kit = this.match.name(i);
         float swing = (float)((t - p.struck) / 0.42);
         float lift = i == server && phase == 1 ? 1.0F : 0.0F;
         this.racketPlayer(
            (float)p.x,
            (float)p.z,
            (float)p.heading,
            (float)p.speed(),
            KIT[kit][0],
            KIT[kit][1],
            SKINS[Math.floorMod(kit * 2 + 1, SKINS.length)],
            t * 9.0 + i * 1.7,
            lift > 0.0F ? 1.0F : swing,
            p.side,
            lift
         );
         this.visibleMatchPlayers++;
      }

      float post = 6.4F;

      for (int k = 0; k < 6; k++) {
         float kx = k < 2 ? post + 1.1F : (k % 2 == 0 ? -9.6F : 9.6F);
         float kz = k < 2 ? (k == 0 ? -1.1F : 1.1F) : (k < 4 ? -18.6F : 18.6F);
         this.player(
            kx, kz, (float)Math.toDegrees(Math.atan2(this.match.ballX - kx, this.match.ballZ - kz)), 0.0F, "1f3a6e", "f4f1e6", SKINS[k % SKINS.length], 0.0
         );
      }

      this.put(
         this.moving,
         true,
         "sphere",
         "d8ea3a",
         (float)this.match.ballX,
         (float)this.match.ballY + 0.14F,
         (float)this.match.ballZ,
         0.17F,
         0.17F,
         0.17F,
         0.0F,
         0.0F,
         false
      );
      float h = 1.9F;
      this.board(0.0F, 30.37F, false);

      for (int i = 0; i < 2; i++) {
         float y = 13.35F - i * 2.25F;
         float s = -6.2F;
         s = this.boardPiece(i == server ? "dot" : "board", s, y, 0.8F, h);
         this.boardPiece("name_" + this.match.name(i), s, y, 3.6F, h * 0.95F);

         for (int k = 0; k < this.match.setsPlayed(); k++) {
            this.boardNumber(Integer.toString(this.match.played(k, i)), -1.55F + k * 1.6F, y, h);
         }

         this.boardNumber(Integer.toString(this.match.games(i)), -1.55F + this.match.setsPlayed() * 1.6F, y, h);
         String points = this.match.pointText(i);
         if (points.equals("AD")) {
            this.boardPiece("ad", 3.65F, y, h, h);
         } else {
            this.boardNumber(points, 3.5F + (2 - points.length()) * h * 0.64F, y, h);
         }
      }

      this.boardPiece("centre_court", -1.6F, 15.6F, 3.2F, 1.5F);
      int what = this.match.event();
      double age = this.match.eventAge();
      long turn = this.match.events();
      float ux = -7.4F;
      if (age < 2.3) {
         String kind = what == 6
            ? "out"
            : (
               what == 7
                  ? "fault"
                  : (
                     what == 8
                        ? "net"
                        : (
                           what == 9
                              ? "ace"
                              : (
                                 what == 10
                                    ? "game"
                                    : (
                                       what == 11
                                          ? "deuce"
                                          : (
                                             what == 12
                                                ? "advantage"
                                                : (what == 13 ? "set" : (what == 14 ? "match" : (what == 15 ? "rest" : (what == 16 ? "crowd" : null))))
                                          )
                                    )
                              )
                        )
                  )
            );
         if (kind != null) {
            boolean called = what == 6 || what == 7;
            boolean crowd = what == 16 || what == 8 || what == 9;
            if (called) {
               this.overlays.say(this.camera, kind, (int)turn, (float)this.match.eventX(), 2.2F, (float)this.match.eventZ(), (float)age, 2.3F);
            } else if (crowd) {
               this.overlays.say(this.camera, kind, (int)turn, 15.0F, 5.5F, MathUtils.clamp((float)this.match.eventZ(), -14.0F, 14.0F), (float)age, 2.3F);
            } else {
               this.overlays.say(this.camera, kind, (int)turn, ux, 4.0F, 0.0F, (float)age, 2.3F);
            }
         }
      }

      if (this.night > 0.15F) {
         for (int j = -1; j <= 1; j += 2) {
            this.overlays.pool(0.0F, 0.2F, j * 8, 30.0F, 0.86F, 1.0F, 0.82F, 0.1F * this.night);
         }
      }
   }

   private void matchLighting(float dt) {
      this.lighting(dt);
      this.headlight.intensity = 0.0F;
      this.floodlight(this.night);
      this.scenicShaders.setScene(this.match.time(), 0.0, this.wetness);
      this.illuminateWindows(this.matchWindows);
   }

   private void matchCamera(float dt) {
      boolean tall = this.camera.viewportWidth < this.camera.viewportHeight;
      float bx = (float)this.match.ballX;
      float bz = (float)this.match.ballZ;
      float ease = 1.8F;
      if (this.match.kind == 0) {
         int phase = this.match.phase();
         boolean wide = phase == 4 || phase == 6 || phase == 5;
         if (tall) {
            this.cameraTarget.set(-68.0F + bx * 0.3F, wide ? 48.0F : 40.0F, wide ? -94.0F : -84.0F + bz * 0.12F);
            this.focusTarget.set(-68.0F + bx * 0.55F, 0.0F, wide ? 2.0F : MathUtils.clamp(bz * 0.6F, -16.0F, 20.0F) + 2.0F);
         } else {
            this.cameraTarget.set(-46.0F + (wide ? 33 : 31), wide ? 30.0F : 27.0F, wide ? 0.0F : bz * 0.55F);
            this.focusTarget.set(-68.0F + (wide ? 0.0F : bx * 0.3F) - 3.0F, 2.5F, wide ? 0.0F : bz * 0.82F);
         }

         MatchSimulation.Player hero = this.match.scorer();
         if (phase == 3 && hero != null) {
            float u = MathUtils.clamp((float)(this.match.eventAge() - 0.6) / 1.2F, 0.0F, 1.0F);
            u *= u * (3.0F - 2.0F * u);
            this.matchPull.set(-68.0F + (float)hero.x, 1.2F, (float)hero.z);
            this.focusTarget.lerp(this.matchPull, (tall ? 0.6F : 0.8F) * u);
            if (tall) {
               this.matchPull.add(0.0F, 27.0F, -46.0F);
            } else {
               this.matchPull.add(26.0F, 13.0F, 0.0F);
            }

            this.cameraTarget.lerp(this.matchPull, (tall ? 0.4F : 0.62F) * u);
            ease = 2.4F;
         }
      } else {
         int phasex = this.match.tennisPhase();
         boolean rest = phasex == 4 || phasex == 5 || phasex == 6;
         if (tall) {
            this.cameraTarget.set(bx * 0.1F, rest ? 23.0F : 21.0F, rest ? -50.0F : -45.0F);
            this.focusTarget.set(bx * 0.2F, 0.0F, rest ? 2.0F : 4.0F);
         } else {
            this.cameraTarget.set(bx * 0.12F, rest ? 14.5F : 12.5F, rest ? -37.0F : -34.0F);
            this.focusTarget.set(bx * 0.2F, 2.2F, 2.0F);
         }

         if (rest) {
            this.focusTarget.x -= 3.0F;
         }
      }

      this.camera.fieldOfView = this.baseFov;
      this.camera.far = 380.0F;
      this.scenicShaders.setFog(170.0F - 60.0F * this.night, 360.0F - 60.0F * this.night);
      if (!this.firstCamera && !this.snapshot.paused) {
         float blend = 1.0F - (float)Math.exp(-dt * ease);
         this.camera.position.lerp(this.cameraTarget, blend);
         this.focus.lerp(this.focusTarget, blend);
      } else {
         this.camera.position.set(this.cameraTarget);
         this.focus.set(this.focusTarget);
         this.firstCamera = false;
      }

      this.camera.up.set(Vector3.Y);
      this.camera.lookAt(this.focus);
      this.camera.update();
   }

   private void renderMatch(float dt, boolean android) {
      if (!this.snapshot.paused) {
         this.match.advance(dt, this.snapshot.charging, this.snapshot.batteryPercent);
      }

      if (this.matchCache == null) {
         this.buildMatch();
      }

      this.matchLighting(dt);
      this.matchCamera(dt);
      this.moving.clear();
      this.rain.clear();
      this.poolUsed.clear();
      this.visibleMatchPlayers = 0;
      this.matchTreesSway();
      if (this.match.kind == 0) {
         this.soccerLife();
      } else {
         this.tennisLife();
      }

      if (this.snapshot.weatherMode == 2) {
         for (int i = 0; i < 70; i++) {
            float x = this.focus.x + (float)(JourneySimulation.noise(i * 17 + 23) * 70.0 - 35.0);
            float z = this.focus.z + (float)(JourneySimulation.noise(i * 37 + 11) * 80.0 - 40.0);
            float y = 1.0F + (float)((JourneySimulation.noise(i * 11) * 20.0 - this.match.time() * 11.0) % 20.0 + 20.0) % 20.0F;
            this.put(this.rain, true, "cylinder", "b2c6bd", x, y, z, 0.025F, 0.9F, 0.025F, 0.0F, -10.0F, false);
         }
      }

      if (this.shadow != null) {
         this.shadowCenter.set(this.focus.x, 0.0F, this.focus.z);
         this.shadow.begin(this.shadowCenter, Vector3.Z);
         Gdx.gl.glEnable(32823);
         Gdx.gl.glPolygonOffset(1.5F, 4.0F);
         this.depthBatch.begin(this.shadow.getCamera());
         this.depthBatch.render(this.matchCache);
         this.depthBatch.render(this.moving);
         this.depthBatch.end();
         Gdx.gl.glDisable(32823);
         this.shadow.end();
      }

      Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
      Gdx.gl.glClearColor(this.sky.r, this.sky.g, this.sky.b, 1.0F);
      Gdx.gl.glClear(16640);
      this.overlays
         .sky(
            this.camera,
            this.sky,
            this.towardSun.set(this.sun.direction).scl(-1.0F),
            this.night,
            this.goldenNow,
            this.snapshot.timeHours,
            this.snapshot.weatherMode,
            this.match.time()
         );
      this.batch.begin(this.camera);
      this.batch.render(this.matchCache, this.environment);
      this.batch.render(this.moving, this.environment);
      if (this.rain.size > 0) {
         this.batch.render(this.rain, this.environment);
      }

      this.batch.end();
      this.overlays.speech(this.camera, false, this.night);
      this.saveClock += dt;
      this.statusClock += dt;
      if (this.saveClock >= 5.0F) {
         this.checkpoint();
      }

      if (this.statusClock >= 1.0F) {
         this.platform.report(this.scenicShaders.usingFallback() ? this.match.status() + " · classic shading" : this.match.status());
         this.statusClock = 0.0F;
      }

      if (android && this.snapshot.paused) {
         this.checkpoint();
         Gdx.graphics.setContinuousRendering(false);
         this.lastAndroidFrameNanos = 0L;
      }
   }

   public int visibleMatchPlayers() {
      return this.visibleMatchPlayers;
   }

   public String diagnostics() {
      return "{\"busRiderFrames\":"
         + this.busRiderFrames
         + ",\"hawkerSaleFrames\":"
         + this.hawkerSaleFrames
         + ",\"depthBits\":"
         + this.actualDepthBits
         + ",\"loadedChunks\":"
         + this.tiles.size()
         + ",\"maxLoadedChunks\":"
         + this.maxTiles
         + ",\"chunkBuilds\":"
         + this.cacheBuilds
         + ",\"trafficActors\":"
         + this.simulation.traffic().size()
         + ",\"pedestrianActors\":"
         + this.simulation.pedestrians().size()
         + ",\"skyFrames\":"
         + this.overlays.skyFrames
         + ",\"sunFrames\":"
         + this.overlays.sunFrames
         + ",\"moonFrames\":"
         + this.overlays.moonFrames
         + ",\"slowestBuildMs\":"
         + Math.round(this.slowestBuild)
         + ",\"slowestBuildLap\":"
         + this.slowestLap
         + ",\"visiblePlayers\":"
         + this.visiblePlayers
         + ",\"visibleBeasts\":"
         + this.visibleBeasts
         + ",\"visiblePeople\":"
         + this.visiblePeople
         + ",\"animatedTrees\":"
         + this.visibleTrees
         + ",\"region\":\""
         + this.simulation.chunkAt(this.simulation.position()).region
         + "\",\"carModel\":"
         + this.snapshot.carModel
         + ",\"rigidV2\":"
         + this.flags.isEnabled(FlagSet.RENDER_RIGID_V2)
         + ",\"vehicleDrawCalls\":"
         + (this.vehicles == null ? 0 : this.vehicles.lastFrameDrawCalls())
         + "}";
   }

   public void resize(int width, int height) {
      if (this.camera != null) {
         this.camera.viewportWidth = Math.max(1, width);
         this.camera.viewportHeight = Math.max(1, height);
         float aspect = this.camera.viewportWidth / this.camera.viewportHeight;
         this.camera.fieldOfView = this.baseFov = aspect > 1.0F ? (float)Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(31.0)) / aspect)) : 44.0F;
         this.camera.update();
      }
   }

   public void pause() {
      this.lastAndroidFrameNanos = 0L;
      this.resumeZeroDelta = true;
      if (this.created && !this.disposed) {
         this.checkpoint();
      }
   }

   public void resume() {
      this.lastAndroidFrameNanos = 0L;
      this.resumeZeroDelta = true;
   }

   public void dispose() {
      if (!this.disposed) {
         this.disposed = true;
         if (this.created) {
            this.checkpoint();
         }

         if (this.batch != null) {
            this.batch.dispose();
         }

         if (this.depthBatch != null) {
            this.depthBatch.dispose();
         }

         if (this.decalBatch != null) {
            this.decalBatch.dispose();
         }

         if (this.decalQuad != null) {
            this.decalQuad.dispose();
            this.decalQuad = null;
         }

         if (this.decalTexture != null) {
            this.decalTexture.dispose();
            this.decalTexture = null;
         }

         if (this.pedestrianBatch != null) {
            this.pedestrianBatch.dispose();
            this.pedestrianBatch = null;
         }

         if (this.shadow != null) {
            this.shadow.dispose();
         }

         for (JourneyApplication.WorldTile tile : this.tiles.values()) {
            tile.dispose();
         }

         this.tiles.clear();
         if (this.matchCache != null) {
            this.matchCache.dispose();
            this.matchCache = null;
         }

         if (this.matchAtlas != null) {
            this.matchAtlas.dispose();
            this.matchAtlas = null;
         }

         if (this.vehicles != null) {
            this.vehicles.dispose();
         }

         if (this.craftModels != null) {
            this.craftModels.dispose();
         }

         if (this.overlays != null) {
            this.overlays.dispose();
         }

         if (this.kit != null) {
            this.kit.dispose();
            this.kit = null;
         }

         if (this.landmarkAtlas != null) {
            this.landmarkAtlas.dispose();
            this.landmarkAtlas = null;
         }

         for (Model model : this.buildingModels) {
            model.dispose();
         }

         this.buildingModels.clear();

         for (Entry<String, Model> entry : this.models.entrySet()) {
            entry.getValue().dispose();
         }

         this.models.clear();
         this.windowMaterials.clear();
         this.buildingTrees.clear();
      }
   }

   private static final class ManagedMeshPool implements MeshPool {
      private final Array<Mesh> free = new Array();
      private final Array<Mesh> used = new Array();

      public Mesh obtain(VertexAttributes attributes, int vertexCount, int indexCount) {
         for (int i = 0; i < this.free.size; i++) {
            Mesh mesh = (Mesh)this.free.get(i);
            if (mesh.getVertexAttributes().equals(attributes) && mesh.getMaxVertices() >= vertexCount && mesh.getMaxIndices() >= indexCount) {
               this.free.removeIndex(i);
               this.used.add(mesh);
               return mesh;
            }
         }

         for (int ix = 0; ix < this.free.size; ix++) {
            if (((Mesh)this.free.get(ix)).getVertexAttributes().equals(attributes)) {
               ((Mesh)this.free.removeIndex(ix)).dispose();
               break;
            }
         }

         int vertices = capacity(vertexCount);
         int indices = capacity(indexCount);
         Mesh mesh = new Mesh(VertexDataType.VertexBufferObjectSubData, true, vertices, indices, attributes);
         this.used.add(mesh);
         return mesh;
      }

      private static int capacity(int value) {
         int n = 256;

         while (n < value) {
            n <<= 1;
         }

         return n;
      }

      public void flush() {
         this.free.addAll(this.used);
         this.used.clear();
      }

      public void dispose() {
         ArrayIterator var1 = this.free.iterator();

         while (var1.hasNext()) {
            Mesh mesh = (Mesh)var1.next();
            mesh.dispose();
         }

         var1 = this.used.iterator();

         while (var1.hasNext()) {
            Mesh mesh = (Mesh)var1.next();
            mesh.dispose();
         }

         this.free.clear();
         this.used.clear();
      }
   }

   private Material additiveDecalMaterial(float r, float g, float b) {
      return new Material(
         new Attribute[]{
            ColorAttribute.createDiffuse(r, g, b, 1.0F),
            TextureAttribute.createDiffuse(this.decalTexture),
            new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE, 0.0F),
            new DepthTestAttribute(GL20.GL_LEQUAL, false),
            IntAttribute.createCullFace(GL20.GL_NONE)
         }
      );
   }

   private void addDecal(Material mat, float x, float y, float z, float yaw, float sx, float sz) {
      if (this.decalQuad != null) {
         ModelInstance item;
         if (this.decalCursor < this.decalPool.size) {
            item = (ModelInstance)this.decalPool.get(this.decalCursor);
         } else {
            item = new ModelInstance(this.decalQuad);
            this.decalPool.add(item);
         }

         this.decalCursor++;
         item.materials.set(0, mat);
         item.transform.setToTranslation(x, y, z).rotate(Vector3.Y, yaw).scale(sx, 1.0F, sz);
         this.decals.add(item);
      }
   }

   private void recordLampPool(float x, float y, float z, float radius, boolean cyan) {
      this.buildingLampPools.add(new JourneyApplication.LampPool(x, y, z, radius, cyan));
   }

   private static final class LampPool {
      final float x;
      final float y;
      final float z;
      final float radius;
      final boolean cyan;

      LampPool(float x, float y, float z, float radius, boolean cyan) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.radius = radius;
         this.cyan = cyan;
      }
   }

   private static final class RadialTextureData implements TextureData {
      private Pixmap prepared;

      public TextureDataType getType() {
         return TextureDataType.Pixmap;
      }

      public boolean isPrepared() {
         return this.prepared != null;
      }

      public void prepare() {
         if (this.prepared == null) {
            int size = 64;
            Pixmap map = new Pixmap(size, size, Pixmap.Format.RGBA8888);
            float center = (size - 1) * 0.5F;
            float inv = 1.0F / center;

            for (int y = 0; y < size; y++) {
               float dy = (y - center) * inv;

               for (int x = 0; x < size; x++) {
                  float dx = (x - center) * inv;
                  float dist = (float)Math.hypot(dx, dy);
                  float alpha = (float)Math.pow(MathUtils.clamp(1.0F - dist, 0.0F, 1.0F), 1.85);
                  map.drawPixel(x, y, Color.rgba8888(1.0F, 1.0F, 1.0F, alpha));
               }
            }

            this.prepared = map;
         }
      }

      public Pixmap consumePixmap() {
         if (this.prepared == null) {
            this.prepare();
         }

         Pixmap result = this.prepared;
         this.prepared = null;
         return result;
      }

      public boolean disposePixmap() {
         return true;
      }

      public void consumeCustomData(int target) {
      }

      public int getWidth() {
         return 64;
      }

      public int getHeight() {
         return 64;
      }

      public Pixmap.Format getFormat() {
         return Pixmap.Format.RGBA8888;
      }

      public boolean useMipMaps() {
         return false;
      }

      public boolean isManaged() {
         return true;
      }
   }

   private static final class MediaBoard {
      final float x;
      final float y;
      final float z;
      final float w;
      final float h;
      final int facing;

      MediaBoard(float x, float y, float z, float w, float h, int facing) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.w = w;
         this.h = h;
         this.facing = facing;
      }
   }

   private static final class TreeVisual {
      final float x;
      final float z;
      final float scale;
      final boolean pine;
      final long seed;
      final String color;

      TreeVisual(float x, float z, float scale, boolean pine, long seed, String color) {
         this.x = x;
         this.z = z;
         this.scale = scale;
         this.pine = pine;
         this.seed = seed;
         this.color = color;
      }
   }

   private final class WorldTile implements RenderableProvider {
      final JourneySimulation.Chunk chunk;
      final ModelCache cache;
      final ArrayList<JourneyApplication.TreeVisual> trees;
      final ArrayList<JourneyApplication.LampPool> lampPools;
      final ArrayList<JourneyApplication.MediaBoard> mediaBoards;
      final Array<Material> windows = new Array();
      final Array<Renderable> cached = new Array();
      ModelCache marketCache;
      ModelCache festiveCache;
      final RenderableProvider market = (out, pool) -> this.shifted(this.marketCache, out, pool);
      final RenderableProvider festive = (out, pool) -> this.shifted(this.festiveCache, out, pool);

      private ModelCache extra(Array<ModelInstance> items) {
         if (items.size == 0) {
            return null;
         } else {
            ModelCache built = new ModelCache(new Sorter(), new JourneyApplication.ManagedMeshPool());
            built.begin();
            ArrayIterator var3 = items.iterator();

            while (var3.hasNext()) {
               ModelInstance model = (ModelInstance)var3.next();
               built.add(model);
            }

            built.end();
            built.getRenderables(this.cached, null);
            var3 = this.cached.iterator();

            while (var3.hasNext()) {
               Renderable renderable = (Renderable)var3.next();
               if ("journey-window".equals(renderable.material.id) && !this.windows.contains(renderable.material, true)) {
                  this.windows.add(renderable.material);
               }
            }

            this.cached.clear();
            return built;
         }
      }

      private void shifted(ModelCache source, Array<Renderable> out, Pool<Renderable> pool) {
         if (source != null) {
            this.cached.clear();
            source.getRenderables(this.cached, pool);
            ArrayIterator var4 = this.cached.iterator();

            while (var4.hasNext()) {
               Renderable item = (Renderable)var4.next();
               Renderable copy = ((Renderable)pool.obtain()).set(item);
               copy.worldTransform.val[14] = copy.worldTransform.val[14] + (float)(this.chunk.start - JourneyApplication.this.origin);
               out.add(copy);
            }

            this.cached.clear();
         }
      }

      WorldTile(JourneySimulation.Chunk chunk) {
         this.chunk = chunk;
         this.trees = new ArrayList<>(JourneyApplication.this.buildingTrees);
         this.lampPools = new ArrayList<>(JourneyApplication.this.buildingLampPools);
         this.mediaBoards = new ArrayList<>(JourneyApplication.this.buildingMediaBoards);
         this.cache = new ModelCache(new Sorter(), new JourneyApplication.ManagedMeshPool());
         this.cache.begin();
         ArrayIterator var3 = JourneyApplication.this.world.iterator();

         while (var3.hasNext()) {
            ModelInstance model = (ModelInstance)var3.next();
            this.cache.add(model);
         }

         this.cache.end();
         this.cache.getRenderables(this.cached, null);
         var3 = this.cached.iterator();

         while (var3.hasNext()) {
            Renderable renderable = (Renderable)var3.next();
            if ("journey-window".equals(renderable.material.id) && !this.windows.contains(renderable.material, true)) {
               this.windows.add(renderable.material);
            }
         }

         this.cached.clear();
         this.marketCache = this.extra(JourneyApplication.this.marketItems);
         this.festiveCache = this.extra(JourneyApplication.this.festiveItems);
      }

      public void getRenderables(Array<Renderable> out, Pool<Renderable> pool) {
         this.cached.clear();
         this.cache.getRenderables(this.cached, pool);
         ArrayIterator var3 = this.cached.iterator();

         while (var3.hasNext()) {
            Renderable source = (Renderable)var3.next();
            Renderable copy = ((Renderable)pool.obtain()).set(source);
            copy.worldTransform.val[14] = copy.worldTransform.val[14] + (float)(this.chunk.start - JourneyApplication.this.origin);
            out.add(copy);
         }

         this.cached.clear();
      }

      void dispose() {
         this.cache.dispose();
         if (this.marketCache != null) {
            this.marketCache.dispose();
         }

         if (this.festiveCache != null) {
            this.festiveCache.dispose();
         }

         this.windows.clear();
      }
   }
}
