// Vehicle data for the Gamer's Oasis vehicle wave. Pure data: vehicles.js turns it into models, textures, recipes,
// give functions, the plugin type table and site data. All names and designs are original.
'use strict';

const I = (id) => `minecraft:${id}`;
// parts from the v5 arsenal (crafted, on operator-only bases)
const GUN_CORE = I('chain_command_block');
const ARCANE_CORE = I('command_block');
const ENERGY_CORE = I('repeating_command_block');
const SPARK = I('test_block'); // Divine Spark (needs a nether star)
const TITAN = I('test_instance_block'); // Titan Plate (needs netherite)
const SHARD = I('debug_stick'); // Asura Shard
const SHRINGA = I('jigsaw'); // Mahisha Shringa (boss drop)
const RATNA = I('structure_block'); // Chandrahas Ratna (boss drop)
// the new part: a Vehicle Engine on an operator-only base
const ENGINE = I('command_block_minecart');
const TIRE = I('black_concrete');

const ENGINE_PART = {
  id: 'vehicle_engine', name: 'Vehicle Engine', base: 'command_block_minecart',
  recipe: { pattern: ['IPI', 'RGR', 'IBI'], key: { I: I('iron_block'), P: I('piston'), R: I('redstone_block'), G: GUN_CORE, B: I('blast_furnace') } },
};

// ------------------------------------------------------------------ archetypes
// mode: ground | boat | hover (skims land and water) | fly (vertical with jump/sneak) | plane (climbs with look pitch)
// speed in blocks per tick, accel per tick, turn in degrees per tick, hp = vehicle health
const ARCH = {
  car: { group: 'Vehicles: Cars', mode: 'ground', speed: 0.72, accel: 0.02, turn: 4.5, hp: 60, step: 1.1, sound: 'engine', fx: 'smoke', recipe: [' G ', 'CEC', 'T T'], key: { G: I('glass'), E: ENGINE, T: TIRE } },
  sport: { group: 'Vehicles: Sports cars', mode: 'ground', speed: 0.98, accel: 0.03, turn: 5, hp: 50, step: 1.1, sound: 'engine_hi', fx: 'smoke', boost: 1.15, recipe: ['CGC', 'CEC', 'TDT'], key: { G: I('glass'), E: ENGINE, T: TIRE, D: I('diamond') } },
  jeep: { group: 'Vehicles: Off-road', mode: 'ground', speed: 0.64, accel: 0.018, turn: 4.2, hp: 90, step: 1.6, sound: 'engine', fx: 'smoke', recipe: ['CGC', 'TET', 'TIT'], key: { G: I('glass'), E: ENGINE, T: TIRE, I: I('iron_block') } },
  truck: { group: 'Vehicles: Trucks', mode: 'ground', speed: 0.52, accel: 0.01, turn: 2.8, hp: 140, step: 1.1, sound: 'engine_lo', fx: 'smoke', recipe: ['CCC', 'CEX', 'TIT'], key: { E: ENGINE, T: TIRE, I: I('iron_block') } },
  bike: { group: 'Vehicles: Bikes', mode: 'ground', speed: 0.82, accel: 0.026, turn: 6, hp: 35, step: 1.1, sound: 'engine_hi', fx: 'smoke', lean: true, recipe: ['CX ', 'TET'], key: { E: ENGINE, T: TIRE } },
  scooter: { group: 'Vehicles: Bikes', mode: 'ground', speed: 0.52, accel: 0.022, turn: 6.5, hp: 30, step: 1.1, sound: 'engine', fx: 'smoke', lean: true, recipe: [' C ', 'XEX', 'T T'], key: { E: ENGINE, T: TIRE } },
  auto: { group: 'Vehicles: Auto-rickshaws', mode: 'ground', speed: 0.48, accel: 0.016, turn: 5.5, hp: 45, step: 1.1, sound: 'engine', fx: 'smoke', recipe: ['XXX', 'CEC', ' T '], key: { E: ENGINE, T: TIRE } },
  tank: { group: 'Vehicles: Tanks', mode: 'ground', speed: 0.34, accel: 0.008, turn: 2.6, hp: 260, step: 1.6, sound: 'engine_lo', fx: 'smoke', spin: true, recipe: ['CXC', 'PEP', 'TTT'], key: { E: ENGINE, T: TIRE, P: TITAN } },
  kart: { group: 'Vehicles: Karts', mode: 'ground', speed: 0.66, accel: 0.032, turn: 7, hp: 30, step: 1.1, sound: 'engine_hi', fx: 'smoke', recipe: ['C C', 'XEX', 'T T'], key: { E: ENGINE, T: TIRE } },
  boat: { group: 'Vehicles: Boats', mode: 'boat', speed: 0.72, accel: 0.02, turn: 4, hp: 50, sound: 'boat', fx: 'splash', recipe: ['C C', 'CEC', 'XXX'], key: { E: ENGINE } },
  hover: { group: 'Vehicles: Boats', mode: 'hover', speed: 0.72, accel: 0.02, turn: 4.5, hp: 60, step: 1.1, sound: 'fan', fx: 'cloud', recipe: ['CBC', 'XEX'], key: { E: ENGINE, B: I('breeze_rod') } },
  plane: { group: 'Vehicles: Aircraft', mode: 'plane', speed: 1.0, accel: 0.016, turn: 3.6, hp: 70, takeoff: 0.55, stall: 0.38, sound: 'prop', fx: 'smoke', recipe: [' L ', 'XEX', 'CTC'], key: { L: I('elytra'), E: ENGINE, T: TIRE } },
  jet: { group: 'Vehicles: Aircraft', mode: 'plane', speed: 1.6, accel: 0.03, turn: 3.2, hp: 90, takeoff: 0.8, stall: 0.6, sound: 'jet', fx: 'flame', boost: 1.2, recipe: [' S ', 'LKL', 'CXC'], key: { S: SPARK, L: I('elytra'), K: ENERGY_CORE } },
  heli: { group: 'Vehicles: Aircraft', mode: 'fly', speed: 0.72, accel: 0.02, turn: 4, hp: 80, climb: 0.32, sound: 'rotor', fx: 'none', recipe: ['BBB', 'CEC', 'X X'], key: { B: I('breeze_rod'), E: ENGINE } },
  skycar: { group: 'Vehicles: Hover cars', mode: 'fly', speed: 0.92, accel: 0.022, turn: 4.5, hp: 70, climb: 0.3, sound: 'hum', fx: 'spark', recipe: ['CLC', 'KEK', 'X X'], key: { L: I('elytra'), K: ENERGY_CORE, E: ENGINE } },
  drone: { group: 'Vehicles: Hover cars', mode: 'fly', speed: 0.62, accel: 0.024, turn: 6, hp: 35, climb: 0.4, sound: 'buzz', fx: 'none', recipe: ['P P', 'KCK', 'PXP'], key: { P: I('phantom_membrane'), K: ENERGY_CORE } },
  carpet: { group: 'Vehicles: Mythic flyers', mode: 'fly', speed: 0.58, accel: 0.02, turn: 5, hp: 40, climb: 0.26, sound: 'magic', fx: 'magic', recipe: ['CCC', 'PAP', ' X '], key: { P: I('phantom_membrane'), A: ARCANE_CORE } },
  vimana: { group: 'Vehicles: Mythic flyers', mode: 'fly', speed: 0.85, accel: 0.02, turn: 3.6, hp: 150, climb: 0.3, sound: 'magic', fx: 'magic', recipe: ['GXG', 'RAR', 'GEG'], key: { G: I('gold_block'), A: ARCANE_CORE, E: ENGINE } },
  ufo: { group: 'Vehicles: Mythic flyers', mode: 'fly', speed: 1.05, accel: 0.03, turn: 8, hp: 120, climb: 0.5, sound: 'ufo', fx: 'glow', recipe: ['GKG', 'SXS', 'CCC'], key: { G: I('glass'), K: ENERGY_CORE, S: SPARK } },
  balloon: { group: 'Vehicles: Mythic flyers', mode: 'fly', speed: 0.26, accel: 0.006, turn: 2.5, hp: 40, climb: 0.12, sound: 'burner', fx: 'flame', recipe: ['CXC', 'S S', 'BFB'], key: { S: I('string'), B: I('oak_planks'), F: I('campfire') } },
};

// ------------------------------------------------------------------ vehicles
// [id, name, arch, body, accent, opts]; opts.c = colour ingredient (C), opts.x = extra ingredient (X), opts.v = variant
// knobs for the model builder, opts.s = stat multipliers, opts.seats = seat count, opts.hue = glow colour
const V = [];
const v = (id, name, arch, body, accent, o = {}) => V.push({ id, name, arch, body, accent, ...o });

// cars
v('car_gully_hatch', 'Gully Hatch', 'car', '#c0392b', '#f5f5f4', { c: I('red_concrete'), v: { style: 'hatch' }, seats: 4, flavor: 'Fits through any lane in the old city' });
v('car_chai_cruiser', 'Chai Cruiser', 'car', '#e8d5a9', '#7c4a1e', { c: I('white_terracotta'), v: { style: 'sedan', chrome: true }, seats: 4, flavor: 'A slow, comfy ride to the nearest tea stall' });
v('car_monsoon_sedan', 'Monsoon Sedan', 'car', '#2563eb', '#e2e8f0', { c: I('blue_concrete'), v: { style: 'sedan' }, seats: 4, flavor: 'Sealed tight against the heaviest rain' });
v('car_mela_wagon', 'Mela Wagon', 'car', '#16a34a', '#facc15', { c: I('green_concrete'), v: { style: 'estate', rack: true }, seats: 4, flavor: 'Loaded to the roof for the village fair' });
v('car_patang_coupe', 'Patang Coupe', 'car', '#ea580c', '#111827', { c: I('orange_concrete'), v: { style: 'coupe', stripe: true }, seats: 2, s: { speed: 1.08 }, flavor: 'Light and quick as a kite on the wind' });
v('car_sadak_saloon', 'Sadak Saloon', 'car', '#1f2937', '#d4a017', { c: I('black_concrete'), v: { style: 'sedan', chrome: true, long: true }, seats: 4, s: { hp: 1.2 }, flavor: 'Gold trim and a silent cabin' });
v('car_kismet_compact', 'Kismet Compact', 'car', '#ec4899', '#ffffff', { c: I('pink_concrete'), v: { style: 'hatch', short: true }, seats: 2, s: { turn: 1.15 }, flavor: 'Small, lucky and always finds parking' });
v('car_pariwar_van', 'Pariwar Van', 'car', '#f1f5f9', '#0d9488', { c: I('white_concrete'), v: { style: 'van' }, seats: 4, s: { speed: 0.9, hp: 1.2 }, flavor: 'Room for the whole family and their luggage' });
// sports cars
v('sport_jhonka_gt', 'Jhonka GT', 'sport', '#facc15', '#111827', { c: I('yellow_concrete'), v: { wing: true, stripe: true }, flavor: 'Gone before you hear it' });
v('sport_bijli_streak', 'Bijli Streak', 'sport', '#06b6d4', '#f8fafc', { c: I('cyan_concrete'), x: ENERGY_CORE, v: { electric: true, glow: 'cyan' }, sound: 'hum', fx: 'spark', flavor: 'All electric, all lightning' });
v('sport_toofan_r', 'Toofan R', 'sport', '#dc2626', '#f8fafc', { c: I('red_concrete'), v: { wing: true }, s: { speed: 1.04 }, flavor: 'A storm on four wheels' });
v('sport_agni_speedster', 'Agni Speedster', 'sport', '#f97316', '#7f1d1d', { c: I('orange_concrete'), v: { open: true, flames: true }, flavor: 'Open top, fire-painted flanks' });
v('sport_cheetah_roadster', 'Cheetah Roadster', 'sport', '#d4a017', '#1c1917', { c: I('yellow_terracotta'), v: { open: true, spots: true }, s: { accel: 1.1 }, flavor: 'Fastest off the line' });
v('sport_kaali_ghata', 'Kaali Ghata', 'sport', '#18181b', '#a855f7', { c: I('black_concrete'), v: { wing: true, glow: 'purple' }, flavor: 'Dark as a storm cloud, with violet underglow' });
v('sport_shikari_s', 'Shikari S', 'sport', '#84cc16', '#111827', { c: I('lime_concrete'), v: { stripe: true }, s: { turn: 1.1 }, flavor: 'Hunts down every corner' });
v('sport_vajra_turbo', 'Vajra Turbo', 'sport', '#cbd5e1', '#1d4ed8', { c: I('light_gray_concrete'), v: { wing: true, stripe: true }, s: { speed: 1.06, hp: 1.1 }, flavor: 'Built hard as a thunderbolt' });
// off-road
v('jeep_pahadi', 'Pahadi Jeep', 'jeep', '#4d5d2a', '#d6d3d1', { c: I('green_terracotta'), v: { open: true, spare: true }, flavor: 'Made for mountain roads' });
v('jeep_dune_basher', 'Dune Basher', 'jeep', '#d6b37a', '#ea580c', { c: I('sandstone'), v: { open: true, cage: true }, s: { speed: 1.08 }, flavor: 'Flies over desert dunes' });
v('jeep_jungle_raja', 'Jungle Raja', 'jeep', '#15803d', '#a16207', { c: I('moss_block'), v: { camo: true, snorkel: true, spare: true }, flavor: 'King of the jungle trails' });
v('jeep_ghati_climber', 'Ghati Climber', 'jeep', '#b91c1c', '#111827', { c: I('red_terracotta'), v: { lightbar: true, spare: true }, s: { turn: 1.1 }, flavor: 'No valley too steep' });
v('jeep_kachcha_crawler', 'Kachcha Crawler', 'jeep', '#78350f', '#f59e0b', { c: I('mud_bricks'), v: { open: true, cage: true, snorkel: true }, s: { hp: 1.15 }, flavor: 'Loves dirt roads and mud' });
v('jeep_ranbhoomi_4x4', 'Ranbhoomi 4x4', 'jeep', '#52525b', '#facc15', { c: I('gray_terracotta'), v: { lightbar: true, camo: true }, s: { hp: 1.3, speed: 0.95 }, flavor: 'Armoured for rough country' });
// trucks
v('truck_dhaba_hauler', 'Dhaba Hauler', 'truck', '#1d4ed8', '#facc15', { c: I('blue_terracotta'), x: I('barrel'), v: { cargo: 'crates' }, flavor: 'Carries supplies from dhaba to dhaba' });
v('truck_rangeela', 'Rangeela Truck', 'truck', '#f97316', '#16a34a', { c: I('orange_terracotta'), x: I('painting'), v: { cargo: 'art' }, flavor: 'Painted in every colour of the highway' });
v('truck_mitti_tipper', 'Mitti Tipper', 'truck', '#eab308', '#3f3f46', { c: I('yellow_terracotta'), x: I('hopper'), v: { cargo: 'tipper' }, flavor: 'Hauls earth for the next big build' });
v('truck_paani_tanker', 'Paani Tanker', 'truck', '#e2e8f0', '#0284c7', { c: I('white_terracotta'), x: I('cauldron'), v: { cargo: 'tank' }, flavor: 'Brings water to every village' });
v('truck_container_raja', 'Container Raja', 'truck', '#dc2626', '#f8fafc', { c: I('red_terracotta'), x: I('chest'), v: { cargo: 'box' }, flavor: 'One big box, anywhere you need it' });
v('truck_highway_haathi', 'Highway Haathi', 'truck', '#57534e', '#f59e0b', { c: I('gray_terracotta'), x: I('anvil'), v: { cargo: 'flat' }, s: { hp: 1.2, speed: 0.92 }, flavor: 'Big and steady as an elephant' });
// bikes
v('bike_dhakad', 'Dhakad Roadster', 'bike', '#111827', '#dc2626', { c: I('black_concrete'), x: I('iron_ingot'), v: { style: 'standard' }, flavor: 'The thump you hear from three streets away' });
v('bike_chhalang', 'Chhalang Dirt Bike', 'bike', '#f97316', '#1f2937', { c: I('orange_concrete'), x: I('slime_ball'), v: { style: 'dirt' }, s: { turn: 1.1 }, step: 1.6, flavor: 'Jumps whatever is in the way' });
v('bike_sher_cruiser', 'Sher Cruiser', 'bike', '#7c2d12', '#d4a017', { c: I('brown_concrete'), x: I('leather'), v: { style: 'cruiser' }, s: { speed: 0.95, hp: 1.2 }, flavor: 'Rides like a lion walks' });
v('bike_patakha', 'Patakha Sport', 'bike', '#dc2626', '#f8fafc', { c: I('red_concrete'), x: I('gunpowder'), v: { style: 'sport' }, s: { speed: 1.12 }, flavor: 'Loud, fast and a little dangerous' });
v('bike_bijli_e', 'Bijli E-Bike', 'bike', '#e2e8f0', '#22d3ee', { c: I('white_concrete'), x: I('copper_ingot'), v: { style: 'sport', electric: true }, sound: 'hum', fx: 'spark', flavor: 'Silent and quick on battery power' });
v('bike_raste_ka_raja', 'Raste ka Raja', 'bike', '#1e3a8a', '#d4d4d8', { c: I('blue_concrete'), x: I('chest'), v: { style: 'touring' }, seats: 2, s: { hp: 1.3 }, flavor: 'Saddlebags packed for a road trip' });
v('bike_ghoda_chopper', 'Ghoda Chopper', 'bike', '#581c87', '#d4a017', { c: I('purple_concrete'), x: I('saddle'), v: { style: 'chopper' }, flavor: 'Long forks and high bars' });
v('bike_kabootar', 'Kabootar Commuter', 'bike', '#64748b', '#f1f5f9', { c: I('gray_concrete'), x: I('feather'), v: { style: 'standard', small: true }, s: { speed: 0.85, accel: 1.1 }, flavor: 'Takes you home every evening' });
// scooters
v('scooter_chhotu', 'Chhotu Scooter', 'scooter', '#0ea5e9', '#f8fafc', { c: I('light_blue_concrete'), x: I('iron_ingot'), flavor: 'Small wheels, big smile' });
v('scooter_mummy', 'Mummy ki Scooty', 'scooter', '#f472b6', '#f8fafc', { c: I('pink_concrete'), x: I('bundle'),v: { basket: true }, flavor: 'Market run, school run, every run' });
v('scooter_aam', 'Aam Scooter', 'scooter', '#facc15', '#16a34a', { c: I('yellow_concrete'), x: I('copper_ingot'), flavor: 'As sweet as a summer mango' });
v('scooter_pappu_moped', 'Pappu Moped', 'scooter', '#b91c1c', '#3f3f46', { c: I('red_concrete'), x: I('lever'), v: { moped: true }, s: { speed: 0.85 }, flavor: 'Pedal to start, then you are off' });
v('scooter_kirana', 'Kirana Delivery Scooter', 'scooter', '#16a34a', '#f8fafc', { c: I('green_concrete'), x: I('barrel'), v: { box: true }, s: { hp: 1.2 }, flavor: 'Groceries delivered in ten minutes' });
// auto-rickshaws
v('auto_teen_pahiya', 'Teen Pahiya Auto', 'auto', '#16a34a', '#facc15', { c: I('green_concrete'), x: I('yellow_wool'), seats: 3, flavor: 'Three wheels, one meter, every road' });
v('auto_neon', 'Neon Auto', 'auto', '#111827', '#22d3ee', { c: I('black_concrete'), x: I('cyan_wool'), v: { glow: 'cyan' }, seats: 3, flavor: 'Glows through the night bazaar' });
v('auto_disco', 'Disco Auto', 'auto', '#7c3aed', '#f472b6', { c: I('purple_concrete'), x: I('magenta_wool'), v: { disco: true }, seats: 3, flavor: 'Comes with lights and loud music' });
v('auto_toto', 'Toto E-Rickshaw', 'auto', '#0ea5e9', '#f8fafc', { c: I('light_blue_concrete'), x: I('white_wool'), v: { electric: true }, sound: 'hum', fx: 'spark', seats: 3, s: { speed: 0.9 }, flavor: 'Electric and quiet' });
v('auto_chhakda', 'Chhakda Cargo', 'auto', '#a16207', '#3f3f46', { c: I('brown_concrete'), x: I('brown_wool'), v: { cargo: true }, seats: 2, s: { hp: 1.3, speed: 0.9 }, flavor: 'Carries anything, even a buffalo' });
// tanks
v('tank_lohasur', 'Lohasur Tank', 'tank', '#4d5d2a', '#27272a', { c: I('green_terracotta'), x: I('iron_block'), flavor: 'An iron demon on tracks' });
v('tank_gadaa', 'Gadaa Tank', 'tank', '#78716c', '#d4a017', { c: I('gray_terracotta'), x: I('anvil'), v: { short: true }, s: { speed: 1.1 }, flavor: 'Hits like a mace' });
v('tank_kumbhkaran', 'Kumbhkaran Heavy', 'tank', '#3f3f46', '#b91c1c', { c: I('black_terracotta'), x: I('netherite_block'), v: { heavy: true }, seats: 3, s: { hp: 1.5, speed: 0.8 }, flavor: 'Huge, slow, and very hard to stop' });
v('tank_nandi', 'Nandi Light Tank', 'tank', '#a3a3a3', '#1d4ed8', { c: I('light_gray_terracotta'), x: I('piston'), v: { light: true }, s: { speed: 1.3, hp: 0.7 }, flavor: 'Fast, loyal and light' });
v('tank_trishul', 'Trishul Siege', 'tank', '#7f1d1d', '#d4a017', { c: I('red_terracotta'), x: I('lightning_rod'), v: { triple: true }, s: { hp: 1.2 }, flavor: 'Three barrels, one target' });
// karts
v('kart_gully', 'Gully Kart', 'kart', '#dc2626', '#facc15', { c: I('red_wool'), x: I('iron_ingot'), flavor: 'Built from scrap for street races' });
v('kart_turbo', 'Turbo Kart', 'kart', '#2563eb', '#f8fafc', { c: I('blue_wool'), x: I('redstone'), v: { wing: true }, s: { speed: 1.1 }, flavor: 'A turbo bolted to a lawnmower' });
v('kart_drift', 'Drift Kart', 'kart', '#f97316', '#111827', { c: I('orange_wool'), x: I('ice'), s: { turn: 1.2 }, flavor: 'Slides around every bend' });
v('kart_rocket', 'Rocket Kart', 'kart', '#a855f7', '#f8fafc', { c: I('purple_wool'), x: I('firework_rocket'), v: { rocket: true, glow: 'orange' }, s: { speed: 1.2, accel: 1.2 }, fx: 'flame', flavor: 'Strapped to a firework' });
v('kart_mini', 'Mini Kart', 'kart', '#22c55e', '#facc15', { c: I('lime_wool'), x: I('copper_ingot'), v: { small: true }, s: { speed: 0.85 }, flavor: 'For the smallest racers' });
// boats
v('boat_nadi_dinghy', 'Nadi Dinghy', 'boat', '#f8fafc', '#0369a1', { c: I('white_wool'), x: I('oak_boat'), v: { style: 'dinghy' }, seats: 2, s: { speed: 0.8 }, flavor: 'A little motorboat for the river' });
v('boat_shikara', 'Shikara Glider', 'boat', '#b45309', '#dc2626', { c: I('red_wool'), x: I('spruce_boat'), v: { style: 'shikara' }, seats: 3, s: { speed: 0.75 }, flavor: 'A long boat with a painted canopy for calm lakes' });
v('boat_machli', 'Machli Speedboat', 'boat', '#0ea5e9', '#f8fafc', { c: I('light_blue_wool'), x: I('birch_boat'), v: { style: 'speed' }, seats: 2, s: { speed: 1.3 }, flavor: 'Darts across the water like a fish' });
v('boat_lehar_jet', 'Lehar Jet Ski', 'boat', '#facc15', '#111827', { c: I('yellow_wool'), x: I('jungle_boat'), v: { style: 'jetski' }, seats: 2, s: { speed: 1.25, turn: 1.3, hp: 0.7 }, flavor: 'Rides the waves' });
v('boat_houseboat', 'Kerala Houseboat', 'boat', '#78350f', '#fde68a', { c: I('brown_wool'), x: I('dark_oak_boat'), v: { style: 'house' }, seats: 4, s: { speed: 0.55, hp: 1.6 }, flavor: 'A floating home with a woven roof' });
v('boat_samudri_dhow', 'Samudri Dhow', 'boat', '#a16207', '#f8fafc', { c: I('white_carpet'), x: I('acacia_boat'), v: { style: 'dhow' }, seats: 4, s: { speed: 0.85, hp: 1.3 }, flavor: 'A trading ship with a great sail' });
// hovercraft
v('hover_daldal', 'Daldal Hovercraft', 'hover', '#65a30d', '#111827', { c: I('lime_concrete'), x: I('slime_block'), seats: 2, flavor: 'Crosses swamp, river and road' });
v('hover_hawa', 'Hawa Skimmer', 'hover', '#e2e8f0', '#0ea5e9', { c: I('white_concrete'), x: I('wind_charge'), v: { sleek: true }, seats: 2, s: { speed: 1.15 }, flavor: 'Rides on a cushion of air' });
v('hover_barf', 'Barf Drifter', 'hover', '#bae6fd', '#1e3a8a', { c: I('light_blue_concrete'), x: I('packed_ice'), seats: 2, s: { turn: 1.15 }, flavor: 'Made for frozen lakes' });
v('hover_sagar', 'Sagar Runner', 'hover', '#1e3a8a', '#f97316', { c: I('blue_concrete'), x: I('prismarine'), v: { big: true }, seats: 4, s: { hp: 1.3 }, flavor: 'Runs from beach to open sea' });
// planes
v('plane_patang_biplane', 'Patang Biplane', 'plane', '#dc2626', '#f8fafc', { c: I('red_concrete'), x: I('white_wool'), v: { style: 'biplane' }, seats: 2, flavor: 'Two wings and a lot of nerve' });
v('plane_kite_trainer', 'Kite Trainer', 'plane', '#facc15', '#1d4ed8', { c: I('yellow_concrete'), x: I('yellow_wool'), v: { style: 'trainer' }, seats: 2, s: { speed: 0.85, turn: 1.15 }, flavor: 'Where every pilot starts' });
v('plane_garud_prop', 'Garud Prop', 'plane', '#475569', '#f97316', { c: I('gray_concrete'), x: I('iron_block'), v: { style: 'fighter' }, seats: 1, s: { speed: 1.15 }, flavor: 'A fast propeller fighter' });
v('plane_kabootar_cargo', 'Kabootar Cargo', 'plane', '#e2e8f0', '#0f766e', { c: I('white_concrete'), x: I('chest'), v: { style: 'cargo' }, seats: 4, s: { speed: 0.85, hp: 1.4 }, flavor: 'Carries a crew and their crates' });
v('plane_jal_pari', 'Jal Pari Seaplane', 'plane', '#0ea5e9', '#f8fafc', { c: I('light_blue_concrete'), x: I('oak_boat'), v: { style: 'seaplane' }, seats: 2, floats: true, flavor: 'Takes off from water' });
v('plane_khet_uddan', 'Khet Uddan Duster', 'plane', '#16a34a', '#facc15', { c: I('green_concrete'), x: I('bone_meal'), v: { style: 'duster' }, seats: 1, s: { turn: 1.2 }, flavor: 'Skims low over the fields' });
// jets
v('jet_vayu', 'Vayu Jet', 'jet', '#cbd5e1', '#1d4ed8', { c: I('light_gray_concrete'), x: I('iron_block'), v: { style: 'fighter' }, flavor: 'Rides the wind god\'s own breath' });
v('jet_toofan_interceptor', 'Toofan Interceptor', 'jet', '#dc2626', '#111827', { c: I('red_concrete'), x: I('redstone_block'), v: { style: 'fighter', twin: true }, s: { speed: 1.06 }, flavor: 'Built to catch anything in the sky' });
v('jet_shyena_stealth', 'Shyena Stealth', 'jet', '#18181b', '#52525b', { c: I('black_concrete'), x: I('echo_shard'), v: { style: 'stealth' }, s: { turn: 1.1 }, flavor: 'A hawk no radar can see' });
v('jet_bijli_fighter', 'Bijli Fighter', 'jet', '#facc15', '#1e3a8a', { c: I('yellow_concrete'), x: I('lightning_rod'), v: { style: 'delta' }, s: { accel: 1.15 }, flavor: 'Strikes like lightning' });
v('jet_aakash_ranger', 'Aakash Ranger', 'jet', '#0f766e', '#f8fafc', { c: I('cyan_concrete'), x: I('diamond_block'), v: { style: 'fighter', big: true }, seats: 2, s: { hp: 1.3, speed: 0.92 }, flavor: 'A two-seat long-range jet' });
v('jet_sonic_raaj', 'Sonic Raaj', 'jet', '#f8fafc', '#dc2626', { c: I('white_concrete'), x: I('netherite_ingot'), v: { style: 'delta', twin: true }, s: { speed: 1.12 }, flavor: 'Breaks the sound barrier for fun' });
// helicopters
v('heli_chakri', 'Chakri Copter', 'heli', '#2563eb', '#f8fafc', { c: I('blue_concrete'), x: I('iron_bars'), seats: 2, flavor: 'Spins up and lifts off anywhere' });
v('heli_bachav', 'Bachav Rescue', 'heli', '#dc2626', '#f8fafc', { c: I('red_concrete'), x: I('iron_chain'), v: { big: true, beacon: true }, seats: 4, s: { hp: 1.2 }, flavor: 'The first to arrive when help is needed' });
v('heli_garjana', 'Garjana Gunship', 'heli', '#3f3f46', '#a3e635', { c: I('gray_concrete'), x: I('iron_block'), v: { gunship: true }, seats: 2, s: { hp: 1.5, speed: 1.08 }, flavor: 'Roars across the battlefield' });
v('heli_lattu_gyro', 'Lattu Gyro', 'heli', '#f97316', '#111827', { c: I('orange_concrete'), x: I('lever'), v: { gyro: true }, seats: 1, s: { speed: 0.9, hp: 0.6, turn: 1.3 }, flavor: 'Spins like a top' });
v('heli_do_pankha', 'Do-Pankha Lifter', 'heli', '#4d5d2a', '#facc15', { c: I('green_terracotta'), x: I('iron_block'), v: { twin: true, big: true }, seats: 4, s: { hp: 1.4, speed: 0.92 }, flavor: 'Two rotors, twice the lift' });
// hover cars
v('skycar_udan_khatola', 'Udan Khatola', 'skycar', '#d4a017', '#7c2d12', { c: I('gold_block'), x: I('amethyst_shard'), v: { glow: 'gold' }, seats: 2, flavor: 'The flying cot of old tales, rebuilt with thrusters' });
v('skycar_sky_taxi', 'Sky Taxi', 'skycar', '#facc15', '#111827', { c: I('yellow_concrete'), x: I('shulker_shell'), v: { glow: 'cyan', taxi: true }, seats: 4, flavor: 'Hail it from any rooftop' });
v('skycar_hover_sedan', 'Hawa Sedan', 'skycar', '#f8fafc', '#2563eb', { c: I('white_concrete'), x: I('phantom_membrane'), v: { glow: 'cyan' }, seats: 4, s: { hp: 1.1 }, flavor: 'A family car that skipped the road' });
v('skycar_chrome_glider', 'Chrome Glider', 'skycar', '#e5e7eb', '#a855f7', { c: I('iron_block'), x: I('amethyst_block'), v: { glow: 'purple', sleek: true }, seats: 2, s: { speed: 1.1 }, flavor: 'Mirror-bright and very fast' });
v('skycar_night_cruiser', 'Raat Cruiser', 'skycar', '#111827', '#22c55e', { c: I('black_concrete'), x: I('glow_ink_sac'), v: { glow: 'green', sleek: true }, seats: 2, s: { speed: 1.05 }, flavor: 'Green underglow across the night sky' });
// drones
v('drone_makkhi', 'Makkhi Drone', 'drone', '#111827', '#22c55e', { c: I('black_concrete'), x: I('string'), flavor: 'Buzzes around like a fly' });
v('drone_quad_rider', 'Quad Rider', 'drone', '#dc2626', '#f8fafc', { c: I('red_concrete'), x: I('iron_ingot'), s: { speed: 1.1 }, flavor: 'Four rotors and a seat' });
v('drone_cargo', 'Cargo Lifter', 'drone', '#f97316', '#3f3f46', { c: I('orange_concrete'), x: I('chest'), v: { big: true }, seats: 2, s: { hp: 1.5, speed: 0.85 }, flavor: 'Hauls a crate and a friend' });
v('drone_bhanvra', 'Bhanvra Drone', 'drone', '#facc15', '#111827', { c: I('yellow_concrete'), x: I('honeycomb'), v: { stripe: true }, s: { turn: 1.15 }, flavor: 'A bumblebee you can ride' });
// carpets
v('carpet_jaadui', 'Jaadui Kaleen', 'carpet', '#b91c1c', '#facc15', { c: I('red_carpet'), x: I('feather'), seats: 2, flavor: 'The classic magic carpet' });
v('carpet_sultani', 'Sultani Carpet', 'carpet', '#1e3a8a', '#d4a017', { c: I('blue_carpet'), x: I('gold_ingot'), seats: 2, s: { speed: 1.1 }, flavor: 'Woven for a sultan\'s palace' });
v('carpet_raat', 'Raat Kaleen', 'carpet', '#1e1b4b', '#a5b4fc', { c: I('black_carpet'), x: I('ender_pearl'), seats: 2, s: { speed: 1.05 }, flavor: 'Covered in stars, flies only by moonlight (and also by day)' });
v('carpet_shahi', 'Shahi Carpet', 'carpet', '#7e22ce', '#f472b6', { c: I('purple_carpet'), x: SHARD, v: { big: true }, seats: 3, s: { hp: 1.4, speed: 1.15 }, flavor: 'Royal, wide and fast' });
// mythic flyers
v('vimana_pushpak', 'Pushpak Vimana', 'vimana', '#d4a017', '#dc2626', { x: RATNA, r: SHRINGA, v: { style: 'temple' }, seats: 4, s: { hp: 1.3 }, flavor: 'The flower-chariot of legend, flying wherever its rider wishes' });
v('vimana_surya_rath', 'Surya Rath', 'vimana', '#f59e0b', '#ef4444', { x: SPARK, r: RATNA, v: { style: 'sun' }, seats: 2, s: { speed: 1.15 }, flavor: 'The chariot of the sun, drawn by blazing horses' });
v('vimana_megh_rath', 'Megh Rath', 'vimana', '#e2e8f0', '#60a5fa', { x: I('lightning_rod'), r: SHRINGA, v: { style: 'cloud' }, seats: 2, flavor: 'A chariot riding a storm cloud' });
v('vimana_garuda_rath', 'Garuda Rath', 'vimana', '#b45309', '#facc15', { x: I('elytra'), r: SHRINGA, v: { style: 'bird' }, seats: 2, s: { speed: 1.2, turn: 1.1 }, flavor: 'Carried on the wings of the king of birds' });
v('vimana_mayura', 'Mayura Vimana', 'vimana', '#0e7490', '#22c55e', { x: I('emerald_block'), r: RATNA, v: { style: 'peacock' }, seats: 2, flavor: 'Fans out a peacock tail in flight' });
// UFOs
v('ufo_grey_saucer', 'Grey Saucer', 'ufo', '#9ca3af', '#22c55e', { c: I('light_gray_concrete'), x: I('beacon'), v: { hue: 'green' }, seats: 2, flavor: 'Nobody knows who built it' });
v('ufo_mothership_mini', 'Mini Mothership', 'ufo', '#374151', '#ef4444', { c: I('gray_concrete'), x: I('conduit'), v: { hue: 'red', big: true }, seats: 3, s: { hp: 1.4, speed: 0.9 }, flavor: 'Small, for a mothership' });
v('ufo_chai_saucer', 'Chai Saucer', 'ufo', '#f5f5f4', '#b45309', { c: I('white_concrete'), x: I('flower_pot'), v: { hue: 'gold', cup: true }, seats: 2, flavor: 'Shaped like the saucer under your tea' });
v('ufo_disco', 'Disco Saucer', 'ufo', '#7c3aed', '#f472b6', { c: I('purple_concrete'), x: I('jukebox'), v: { hue: 'magenta', disco: true }, seats: 2, s: { turn: 1.2 }, flavor: 'Lands only where the party is' });
// balloons
v('balloon_gubbara', 'Gubbara Balloon', 'balloon', '#dc2626', '#facc15', { c: I('red_wool'), x: I('yellow_wool'), seats: 3, flavor: 'Drifts gently over the fields' });
v('balloon_mela', 'Mela Balloon', 'balloon', '#7c3aed', '#22c55e', { c: I('purple_wool'), x: I('lime_wool'), seats: 3, s: { speed: 1.1 }, flavor: 'A festival balloon with rainbow stripes' });

module.exports = { I, ARCH, VEHICLES: V, ENGINE, ENGINE_PART, GUN_CORE, ARCANE_CORE, ENERGY_CORE, SPARK, TITAN, SHARD, SHRINGA, RATNA };
