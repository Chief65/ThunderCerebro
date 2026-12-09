import * as THREE from './vendor/three.module.min.js';
import { OrbitControls } from './vendor/OrbitControls.js';

export async function startViewer(options) {


    const params = new URLSearchParams(window.location.search);
    const isEmbed = params.get('embed') === '1';
    const hideHud = params.get('hud') === '0';
    const initialPet = options.petId;
    const initialSkin = options.skin || '';

    if (!isEmbed) {
      document.body.classList.add('standalone');
    } else {
      document.getElementById('pet-tabs').classList.add('hidden');
    }
    if (hideHud) {
      document.querySelector('.hud-top').classList.add('hidden');
      document.querySelector('.hud-bottom').classList.add('hidden');
    }

    const container = document.getElementById('canvas-container');
    const scene = new THREE.Scene();

    const camera = new THREE.PerspectiveCamera(35, Math.max(1,container.clientWidth) / Math.max(1,container.clientHeight), 0.1, 200);
    camera.position.set(14, 7, 25);

    const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.setSize(Math.max(1,container.clientWidth), Math.max(1,container.clientHeight));
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.setClearColor(0x000000,0);
    scene.background = null;
    renderer.domElement.style.background = 'transparent';
    container.appendChild(renderer.domElement);

    const controls = new OrbitControls(camera, renderer.domElement);
    controls.enableDamping = true;
    controls.dampingFactor = 0.08;
    controls.enablePan = false;
    // En modo embed desactivamos zoom por defecto para no secuestrar el scroll de la tienda Tebex
    controls.enableZoom = params.has('zoom') ? params.get('zoom') === '1' : !isEmbed;
    controls.minDistance = 14;
    controls.maxDistance = 42;
    controls.target.set(0, 1.0, 0);
    controls.autoRotate = params.get('autorotate') !== '0';
    controls.autoRotateSpeed = 1.6;
    if (!controls.autoRotate) {
      document.getElementById('btn-autorotate').classList.remove('active');
    }

    // Iluminacion estilo Minecraft (ambiente + direccional superior/frontal + contra)
    scene.add(new THREE.AmbientLight(0xffffff, 0.72));
    const dirLight = new THREE.DirectionalLight(0xffffff, 0.85);
    dirLight.position.set(12, 24, 18);
    scene.add(dirLight);
    const backLight = new THREE.DirectionalLight(0xdbeafe, 0.35);
    backLight.position.set(-14, 10, -16);
    scene.add(backLight);

    const texLoader = new THREE.TextureLoader();
    texLoader.setCrossOrigin('anonymous');

    const textureCache = new Map();
    function loadPixelTexture(url) {
      if (textureCache.has(url)) return textureCache.get(url);
      const promise = new Promise((resolve,reject) => {
        let expired=false;
        const timeout=setTimeout(()=>{expired=true;reject(new Error('No se pudo cargar la textura: '+url));},8000);
        texLoader.load(url, tex => {
          clearTimeout(timeout);
          if(expired || disposed){tex.dispose();reject(new Error('Carga cancelada'));return;}
          tex.magFilter=THREE.NearestFilter;tex.minFilter=THREE.NearestFilter;
          tex.colorSpace=THREE.SRGBColorSpace;tex.generateMipmaps=false;resolve(tex);
        },undefined,()=>{clearTimeout(timeout);reject(new Error('No se pudo cargar la textura: '+url));});
      });
      textureCache.set(url,promise);return promise;
    }
    let disposed=false, animationFrame=0, loadRequest=0,renderStarted=false;
    function disposeModel(model){
      const geometries=new Set(),materials=new Set();
      model.traverse(obj=>{if(obj.geometry)geometries.add(obj.geometry);if(obj.material)(Array.isArray(obj.material)?obj.material:[obj.material]).forEach(m=>materials.add(m));});
      geometries.forEach(g=>g.dispose());materials.forEach(m=>m.dispose());
    }
    // Asigna UVs por cara en BoxGeometry (orden Three.js: +X, -X, +Y, -Y, +Z, -Z)
    function createMinecraftBox(w, h, d, texture, texW, texH, faceRects, isOverlay = false) {
      const geo = new THREE.BoxGeometry(w, h, d);
      const uvAttr = geo.attributes.uv;
      const order = ['left', 'right', 'top', 'bottom', 'front', 'back'];

      for (let f = 0; f < 6; f++) {
        const rect = faceRects[order[f]];
        const baseIdx = f * 4;
        if (!rect) {
          for (let i = 0; i < 4; i++) uvAttr.setXY(baseIdx + i, 0, 0);
          continue;
        }
        const [u0px, v0px, u1px, v1px] = rect;
        const u0 = u0px / texW;
        const u1 = u1px / texW;
        const vTop = 1.0 - v0px / texH;
        const vBot = 1.0 - v1px / texH;

        uvAttr.setXY(baseIdx + 0, u0, vTop);
        uvAttr.setXY(baseIdx + 1, u1, vTop);
        uvAttr.setXY(baseIdx + 2, u0, vBot);
        uvAttr.setXY(baseIdx + 3, u1, vBot);
      }
      uvAttr.needsUpdate = true;

      const mat = new THREE.MeshLambertMaterial({
        map: texture,
        transparent: true,
        alphaTest: isOverlay ? 0.1 : 0.5,
        side: isOverlay ? THREE.DoubleSide : THREE.FrontSide,
      });
      return new THREE.Mesh(geo, mat);
    }

    // Extrusion voxel 3D del item 16x16 en la mano (con pivote en la empuñadura)
    function createExtrudedItemMesh(texture, scale = 0.42) {
      const img = texture.image;
      const canvas = document.createElement('canvas');
      canvas.width = img.width;
      canvas.height = img.height;
      const ctx = canvas.getContext('2d');
      ctx.drawImage(img, 0, 0);
      const data = ctx.getImageData(0, 0, img.width, img.height).data;

      const group = new THREE.Group();
      const voxelGeo = new THREE.BoxGeometry(scale, scale, scale);
      const w = img.width;
      const h = img.height;

      // En texturas 16x16 de Minecraft, la empuñadura esta abajo-izquierda (px~2, py~13)
      // Desplazamos el origen local a la empuñadura para que encaje en la mano
      const handlePx = 2.5;
      const handlePy = h - 3.5;

      for (let py = 0; py < h; py++) {
        for (let px = 0; px < w; px++) {
          const idx = (py * w + px) * 4;
          const a = data[idx + 3];
          if (a < 128) continue;

          const color = new THREE.Color(data[idx] / 255, data[idx + 1] / 255, data[idx + 2] / 255);
          const mat = new THREE.MeshLambertMaterial({ color });
          const mesh = new THREE.Mesh(voxelGeo, mat);
          mesh.position.set(
            (px - handlePx) * scale,
            (handlePy - py) * scale,
            0
          );
          group.add(mesh);
        }
      }
      return group;
    }

    // Cargar texturas exactas de particulas vanilla Minecraft (generic_0 .. generic_7)
    const particleTextures = [];
    for(let i=0;i<8;i++){
      const tex=texLoader.load(`assets/particles/generic_${i}.png`);
      tex.magFilter=THREE.NearestFilter;tex.minFilter=THREE.NearestFilter;
      tex.colorSpace=THREE.SRGBColorSpace;particleTextures.push(tex);
    }

    const petsManifest = options.manifest;
    let currentPetId = initialPet;
    let petRoot = null;
    let currentPetData = null;

    // Pool de particulas 3D (Sprites billboard como Minecraft)
    const particleGroup = new THREE.Group();
    scene.add(particleGroup);
    const activeParticles = [];
    let lastParticleTick = -1;

    function clearParticles() {
      while (particleGroup.children.length > 0) {
        const c = particleGroup.children[0];
        c.material.dispose();
        particleGroup.remove(c);
      }
      activeParticles.length = 0;
      lastParticleTick = -1;
    }

    async function loadPet(petId, customSkinNick = '') {
      const pet = petsManifest[petId];
      if (!pet) throw new Error('Mascota no registrada: '+petId);
      const requestId=++loadRequest;
      currentPetId = petId;
      currentPetData = pet;

      // Actualizar tabs UI
      document.querySelectorAll('.pet-tab').forEach((el) => {
        el.classList.toggle('active', el.dataset.id === petId);
      });

      const skinBox = document.getElementById('skin-box');
      if (pet.isPlayerSkin && !isEmbed) {
        skinBox.classList.remove('hidden');
      } else {
        skinBox.classList.add('hidden');
      }

      const group = new THREE.Group();

      // 1. Cabeza (Small ArmorStand = 0.75x -> 6x6x6)
      let headTex;
      if (pet.isPlayerSkin && customSkinNick) {
        try {
          headTex = await loadPixelTexture(`https://mc-heads.net/skin/${encodeURIComponent(customSkinNick)}`);
        } catch {
          headTex = await loadPixelTexture(pet.assets.head);
        }
      } else {
        headTex = await loadPixelTexture(pet.assets.head);
      }

      const headUVs = {
        front:  [8, 8, 16, 16],
        back:   [24, 8, 32, 16],
        right:  [0, 8, 8, 16],
        left:   [16, 8, 24, 16],
        top:    [8, 0, 16, 8],
        bottom: [16, 0, 24, 8],
      };
      const hatUVs = {
        front:  [40, 8, 48, 16],
        back:   [56, 8, 64, 16],
        right:  [32, 8, 40, 16],
        left:   [48, 8, 56, 16],
        top:    [40, 0, 48, 8],
        bottom: [48, 0, 56, 8],
      };

      const headMesh = createMinecraftBox(6.0, 6.0, 6.0, headTex, 64, 64, headUVs);
      headMesh.position.set(0, 6.0, 0);
      group.add(headMesh);

      const hatMesh = createMinecraftBox(6.5, 6.5, 6.5, headTex, 64, 64, hatUVs, true);
      hatMesh.position.set(0, 6.0, 0);
      group.add(hatMesh);

      // 2. Pechera + Brazos (Small ArmorStand = 0.5x)
      if (pet.type === 'HALF_BODY' && pet.assets.armor) {
        const armorTex = await loadPixelTexture(pet.assets.armor);

        const torsoUVs = {
          front:  [20, 20, 28, 32],
          back:   [32, 20, 40, 32],
          right:  [16, 20, 20, 32],
          left:   [28, 20, 32, 32],
          top:    [20, 16, 28, 20],
          bottom: [28, 16, 36, 20],
        };
        const torsoMesh = createMinecraftBox(4.5, 6.5, 2.5, armorTex, 64, 32, torsoUVs, true);
        torsoMesh.position.set(0, 0, 0);
        group.add(torsoMesh);

        // Brazo derecho (-X en MC)
        const rArmUVs = {
          front:  [44, 20, 48, 32],
          back:   [52, 20, 56, 32],
          right:  [40, 20, 44, 32],
          left:   [48, 20, 52, 32],
          top:    [44, 16, 48, 20],
          bottom: [48, 16, 52, 20],
        };
        const rArmPivot = new THREE.Group();
        rArmPivot.position.set(-3.45, 2.4, 0);
        const rArmMesh = createMinecraftBox(2.4, 6.4, 2.4, armorTex, 64, 32, rArmUVs, true);
        rArmMesh.position.set(0, -2.5, 0);
        rArmPivot.add(rArmMesh);
        rArmPivot.rotation.set(-0.45, 0, 0.10);
        group.add(rArmPivot);

        // Brazo izquierdo (+X)
        const lArmUVs = {
          front:  [48, 20, 44, 32],
          back:   [56, 20, 52, 32],
          left:   [44, 20, 40, 32],
          right:  [52, 20, 48, 32],
          top:    [48, 16, 44, 20],
          bottom: [52, 16, 48, 20],
        };
        const lArmPivot = new THREE.Group();
        lArmPivot.position.set(3.45, 2.4, 0);
        const lArmMesh = createMinecraftBox(2.4, 6.4, 2.4, armorTex, 64, 32, lArmUVs, true);
        lArmMesh.position.set(0, -2.5, 0);
        lArmPivot.add(lArmMesh);
        lArmPivot.rotation.set(0.12, 0, -0.10);
        group.add(lArmPivot);

        // 3. Item en mano derecha: Ry(90)*Rz(90) mapea (x,y) -> (0, x, y), hoja hacia +Z/+Y y gancho de guadaña hacia delante/abajo
        if (pet.assets.item) {
          const itemTex = await loadPixelTexture(pet.assets.item);
          const itemMesh = createExtrudedItemMesh(itemTex, 0.42);
          itemMesh.position.set(0, -5.2, 0.2);
          itemMesh.rotation.set(0, Math.PI / 2, Math.PI / 2);
          rArmPivot.add(itemMesh);
        }
      }

      if(disposed || requestId!==loadRequest){disposeModel(group);return;}
      if(petRoot){disposeModel(petRoot);scene.remove(petRoot);}
      clearParticles();petRoot=group;scene.add(petRoot);
      options.onReady(petId);

    }

    function randGauss() {
      return (Math.random() + Math.random() - 1.0);
    }

    function spawnParticles(pet, bobY) {
      const pCfg = pet.particles;
      if (!pCfg || !pCfg.enabled) return;

      const isDust = pCfg.type === 'DUST';
      const baseColor = isDust ? new THREE.Color(pCfg.color) : new THREE.Color(0x4a4a4a);
      // En Minecraft, armorStand.getLocation() es la base (pies = y=-9.0 en este modelo)
      const yBase = bobY - 9.0 + pCfg.yOffset * 16.0;

      for (let i = 0; i < pCfg.count; i++) {
        if (activeParticles.length >= 30) break;
        const mat = new THREE.SpriteMaterial({
          map: particleTextures[7],
          color: baseColor,
          transparent: true,
          opacity: isDust ? 0.95 : 0.65,
          depthWrite: false,
        });
        const sprite = new THREE.Sprite(mat);
        sprite.position.set(
          randGauss() * 1.6,
          yBase + randGauss() * (isDust ? 0.96 : 1.28),
          randGauss() * 1.6
        );
        const scale = isDust ? 1.25 : 1.8;
        sprite.scale.set(scale, scale, 1);
        particleGroup.add(sprite);

        activeParticles.push({
          sprite,
          vx: (Math.random() - 0.5) * 0.25,
          vy: isDust ? 0.12 + Math.random() * 0.15 : 0.85 + Math.random() * 0.35,
          vz: (Math.random() - 0.5) * 0.25,
          age: 0,
          maxAge: isDust ? 0.85 : 1.05,
          isDust,
          baseScale: scale,
        });
      }
    }

    const clock = new THREE.Clock();
    function animate() {
      animationFrame=0;
      if(disposed || document.hidden){clock.getDelta();return;}
      animationFrame=requestAnimationFrame(animate);

      const dt = Math.min(clock.getDelta(), 0.1);
      const elapsed = clock.elapsedTime;
      const ticks = elapsed * 20.0; // 20 TPS como Minecraft

      if (petRoot && currentPetData) {
        const bob = currentPetData.bobbing;
        const bobY = bob.enabled ? Math.sin(ticks * bob.speed) * (bob.amplitude * 16.0) : 0;
        petRoot.position.y = bobY;

        const curTickInt = Math.floor(ticks);
        const interval = Math.max(1, currentPetData.particles.intervalTicks || 4);
        if (curTickInt !== lastParticleTick && curTickInt % interval === 0) {
          lastParticleTick = curTickInt;
          spawnParticles(currentPetData, bobY);
        }
      }

      // Actualizar particulas (ciclo exacto generic_7 -> generic_0 de Minecraft)
      for (let i = activeParticles.length - 1; i >= 0; i--) {
        const p = activeParticles[i];
        p.age += dt;
        if (p.age >= p.maxAge) {
          particleGroup.remove(p.sprite);
          p.sprite.material.dispose();
          activeParticles.splice(i, 1);
          continue;
        }
        const frac = p.age / p.maxAge;
        const frameIdx = Math.max(0, Math.min(7, 7 - Math.floor(frac * 8)));
        if (p.sprite.material.map !== particleTextures[frameIdx]) {
          p.sprite.material.map = particleTextures[frameIdx];
          p.sprite.material.needsUpdate = true;
        }
        p.sprite.position.x += p.vx * dt;
        p.sprite.position.y += p.vy * dt;
        p.sprite.position.z += p.vz * dt;
        p.sprite.material.opacity = (1.0 - frac * 0.6) * (p.isDust ? 0.95 : 0.65);
      }

      controls.update();
      try { renderer.render(scene, camera); } catch(error) { dispose();options.onError(error); }
    }

    function resize(){
      camera.aspect=Math.max(1,container.clientWidth)/Math.max(1,container.clientHeight);
      camera.updateProjectionMatrix();renderer.setSize(Math.max(1,container.clientWidth),Math.max(1,container.clientHeight));
    }
    function onVisibility(){
      if(disposed || !renderStarted)return;
      if(document.hidden){cancelAnimationFrame(animationFrame);animationFrame=0;clock.getDelta();}
      else if(!animationFrame){clock.getDelta();animate();}
    }
    function dispose(){
      if(disposed)return;disposed=true;loadRequest++;cancelAnimationFrame(animationFrame);
      window.removeEventListener('resize',resize);document.removeEventListener('visibilitychange',onVisibility);controls.dispose();clearParticles();
      if(petRoot)disposeModel(petRoot);
      particleTextures.forEach(tex=>tex.dispose());
      textureCache.forEach(promise=>promise.then(tex=>tex.dispose()).catch(()=>{}));
      renderer.dispose();renderer.forceContextLoss();renderer.domElement.remove();
    }
    renderer.domElement.addEventListener('webglcontextlost',event=>{
      if(disposed)return;event.preventDefault();options.onError(new Error('Se perdió el contexto WebGL.'));
    });
    window.addEventListener('resize',resize);
    document.addEventListener('visibilitychange',onVisibility);
    try {
      await loadPet(initialPet,initialSkin);
      renderStarted=true;animate();
      return {loadPet,dispose,setAutoRotate(value){controls.autoRotate=value;},getAutoRotate(){return controls.autoRotate;}};
    }catch(error){dispose();throw error;}

}
