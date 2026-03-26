import { Line, PointMaterial, Points } from "@react-three/drei";
import { Canvas, useFrame } from "@react-three/fiber";
import { useEffect, useMemo, useRef, useState } from "react";
import * as THREE from "three";

interface DeepSpaceSceneProps {
  variant: "landing" | "workspace";
  className?: string;
}

interface ParticleCloudProps {
  count: number;
  radius: number;
  hue: string;
  opacity: number;
  speed: number;
  size: number;
}

function useMotionProfile() {
  const [reducedMotion, setReducedMotion] = useState(false);
  const [mobile, setMobile] = useState(false);

  useEffect(() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    const handleMedia = () => setReducedMotion(media.matches);
    const handleResize = () => setMobile(window.innerWidth < 900);

    handleMedia();
    handleResize();

    media.addEventListener("change", handleMedia);
    window.addEventListener("resize", handleResize);

    return () => {
      media.removeEventListener("change", handleMedia);
      window.removeEventListener("resize", handleResize);
    };
  }, []);

  return {
    reducedMotion,
    mobile
  };
}

function ParticleCloud({ count, radius, hue, opacity, speed, size }: ParticleCloudProps) {
  const pointsRef = useRef<THREE.Points>(null);
  const positions = useMemo(() => {
    const output = new Float32Array(count * 3);

    for (let index = 0; index < count; index += 1) {
      const theta = Math.random() * Math.PI * 2;
      const phi = Math.acos(2 * Math.random() - 1);
      const distance = radius * (0.32 + Math.random() * 0.74);

      output[index * 3] = distance * Math.sin(phi) * Math.cos(theta);
      output[index * 3 + 1] = distance * Math.sin(phi) * Math.sin(theta) * 0.5;
      output[index * 3 + 2] = distance * Math.cos(phi);
    }

    return output;
  }, [count, radius]);

  useFrame((state, delta) => {
    if (!pointsRef.current) {
      return;
    }

    pointsRef.current.rotation.y += delta * speed;
    pointsRef.current.rotation.x = THREE.MathUtils.lerp(
      pointsRef.current.rotation.x,
      state.pointer.y * 0.08,
      0.028
    );
    pointsRef.current.rotation.z = THREE.MathUtils.lerp(
      pointsRef.current.rotation.z,
      state.pointer.x * 0.06,
      0.025
    );
  });

  return (
    <Points ref={pointsRef} positions={positions} stride={3} frustumCulled={false}>
      <PointMaterial
        transparent
        color={hue}
        size={size}
        opacity={opacity}
        sizeAttenuation
        depthWrite={false}
      />
    </Points>
  );
}

function OrbitField({ variant, reducedMotion }: { variant: DeepSpaceSceneProps["variant"]; reducedMotion: boolean }) {
  const groupRef = useRef<THREE.Group>(null);

  const orbits = useMemo(() => {
    const specs =
      variant === "landing"
        ? [
            { radiusX: 5.8, radiusY: 2.15, color: "#d2e2ef", tilt: 0.24, opacity: 0.2 },
            { radiusX: 4.6, radiusY: 1.45, color: "#9bb8ce", tilt: -0.32, opacity: 0.18 },
            { radiusX: 6.8, radiusY: 2.8, color: "#6a7f93", tilt: 0.48, opacity: 0.12 }
          ]
        : [
            { radiusX: 3.8, radiusY: 1.2, color: "#d2e2ef", tilt: 0.14, opacity: 0.12 },
            { radiusX: 2.9, radiusY: 0.92, color: "#8197aa", tilt: -0.18, opacity: 0.08 }
          ];

    return specs.map((orbit) => {
      const points: [number, number, number][] = [];
      for (let index = 0; index <= 120; index += 1) {
        const angle = (index / 120) * Math.PI * 2;
        points.push([
          Math.cos(angle) * orbit.radiusX,
          Math.sin(angle) * orbit.radiusY,
          Math.sin(angle * 1.35) * 0.16
        ]);
      }
      return {
        ...orbit,
        points
      };
    });
  }, [variant]);

  useFrame((state, delta) => {
    if (!groupRef.current || reducedMotion) {
      return;
    }

    groupRef.current.rotation.y += delta * (variant === "landing" ? 0.026 : 0.018);
    groupRef.current.rotation.x = THREE.MathUtils.lerp(
      groupRef.current.rotation.x,
      state.pointer.y * 0.05,
      0.02
    );
  });

  return (
    <group ref={groupRef}>
      {orbits.map((orbit) => (
        <group key={`${orbit.radiusX}-${orbit.radiusY}`} rotation={[orbit.tilt, 0, orbit.tilt * 0.55]}>
          <Line points={orbit.points} color={orbit.color} transparent opacity={orbit.opacity} lineWidth={1} />
        </group>
      ))}
    </group>
  );
}

function CoreMarker({ variant, reducedMotion }: { variant: DeepSpaceSceneProps["variant"]; reducedMotion: boolean }) {
  const coreRef = useRef<THREE.Mesh>(null);
  const haloRef = useRef<THREE.Mesh>(null);

  useFrame((state) => {
    if (!coreRef.current || !haloRef.current || reducedMotion) {
      return;
    }

    const pulse = 1 + Math.sin(state.clock.elapsedTime * (variant === "landing" ? 0.8 : 0.55)) * 0.04;
    coreRef.current.scale.setScalar(pulse);
    haloRef.current.scale.setScalar(1.1 + Math.cos(state.clock.elapsedTime * 0.65) * 0.03);
  });

  return (
    <group>
      <mesh ref={haloRef}>
        <sphereGeometry args={[variant === "landing" ? 1.08 : 0.62, 36, 36]} />
        <meshBasicMaterial color="#a3bed4" transparent opacity={variant === "landing" ? 0.08 : 0.03} />
      </mesh>
      <mesh ref={coreRef}>
        <sphereGeometry args={[variant === "landing" ? 0.42 : 0.22, 32, 32]} />
        <meshBasicMaterial color="#dcebf6" transparent opacity={variant === "landing" ? 0.22 : 0.08} />
      </mesh>
    </group>
  );
}

function SceneContent({ variant }: { variant: DeepSpaceSceneProps["variant"] }) {
  const { reducedMotion, mobile } = useMotionProfile();
  const landing = variant === "landing";

  return (
    <>
      <fog attach="fog" args={["#070a0f", 7, 20]} />
      <ambientLight intensity={landing ? 0.72 : 0.58} color="#d9e7f2" />
      <pointLight position={[0, 0, 5]} intensity={landing ? 8 : 5} color="#c5d8e7" />
      <pointLight position={[-3, 1, -2]} intensity={landing ? 5 : 3} color="#8297aa" />

      <ParticleCloud
        count={landing ? (mobile ? 340 : 620) : mobile ? 70 : 120}
        radius={landing ? 9.5 : 6.4}
        hue="#d9e6f2"
        opacity={landing ? 0.38 : 0.14}
        speed={landing ? 0.012 : 0.005}
        size={landing ? 0.024 : 0.018}
      />
      <ParticleCloud
        count={landing ? (mobile ? 180 : 320) : mobile ? 30 : 56}
        radius={landing ? 6.8 : 4.4}
        hue="#7f97ab"
        opacity={landing ? 0.22 : 0.1}
        speed={landing ? -0.009 : -0.004}
        size={landing ? 0.03 : 0.022}
      />

      <OrbitField variant={variant} reducedMotion={reducedMotion} />
      <CoreMarker variant={variant} reducedMotion={reducedMotion} />
    </>
  );
}

export default function DeepSpaceScene({ variant, className }: DeepSpaceSceneProps) {
  const { reducedMotion } = useMotionProfile();

  return (
    <div className={className} aria-hidden="true">
      <Canvas
        camera={{ position: [0, 0, variant === "landing" ? 8.5 : 7.4], fov: 46 }}
        dpr={[1, reducedMotion ? 1.15 : 1.55]}
        gl={{ alpha: true, antialias: true, powerPreference: "high-performance" }}
      >
        <SceneContent variant={variant} />
      </Canvas>
    </div>
  );
}
