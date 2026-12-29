"""Hand-written lines for collection items, used where a recipe says too little. See describe.py.

Each line of a block is "item: text". The block's name is the mod the items come from.
"""

LINES = {
    "create": """
shaft: Carries rotation in a straight line. Everything in Create starts here.
cogwheel: Turns its neighbors, and speeds up or slows down next to a large one.
large_cogwheel: Drives a small cogwheel at twice the speed.
gearbox: Splits rotation four ways from one block.
vertical_gearbox: A gearbox on its side, to send rotation up and down.
clutch: Cuts the rotation while it has a redstone signal.
gearshift: Reverses the rotation while it has a redstone signal.
encased_chain_drive: Passes rotation along a row of these without cogwheels.
adjustable_chain_gearshift: A chain drive that changes speed with the strength of a redstone signal.
chain_conveyor: Carries packages and players along chains through the air.
belt_connector: Use it on two shafts to join them with a belt that moves items.
sequenced_gearshift: Turns by exact steps that you program, one after the other.
rotation_speed_controller: Sets the exact speed of the large cogwheel on top of it.
speedometer: Shows how fast a shaft is turning.
stressometer: Shows how much power your machines use and how much is left.
hand_crank: Hold right-click to turn it yourself. It makes you hungry.
water_wheel: Free power from flowing water.
large_water_wheel: Slower than a small water wheel, but much stronger.
windmill_bearing: Glue on wool or sails and let the wind power your machines.
steam_engine: Put it on a hot fluid tank full of water for a lot of power.
flywheel: A big brass wheel that looks great on any machine.
goggles: Wear them and look at machines to see their speed and stress.
wrench: Turns and picks up Create blocks.
millstone: Grinds wheat into flour, and much more.
crushing_wheel: Drop things between a pair of them to crush ore into more metal.
mechanical_press: Presses ingots into sheets and packs things in a basin.
mechanical_mixer: Mixes what is in the basin below it, such as brass over a flame.
basin: Holds items and fluids for the mixer or press above it.
empty_blaze_burner: Use it on a blaze to catch one. The blaze then heats your basins and boilers.
depot: Holds one stack in place while machines work on it.
weighted_ejector: Flings items, or you, to a spot you choose.
encased_fan: Blows things around. Through water it washes, through lava it smelts.
nozzle: Put it on a fan to blow in every direction at once.
turntable: Spins whoever stands on it.
deployer: Clicks, places and hits like a player would.
mechanical_crafter: Join many of them for recipes too big for a crafting table.
mechanical_arm: Picks items up here and puts them down there, exactly where you say.
mechanical_drill: Breaks the blocks in front of it. Great on a moving contraption.
mechanical_saw: Cuts wood, and fells whole trees.
mechanical_harvester: Harvests and replants crops as it moves over them.
mechanical_plough: Tills soil and clears snow and tracks as it moves.
mechanical_roller: Flattens and paves the ground as it moves.
chute: Drops items straight down.
smart_chute: A chute with a filter that also reacts to redstone.
andesite_funnel: Moves items one by one between belts and chests.
brass_funnel: A funnel with a filter that moves whole stacks.
andesite_tunnel: Covers a belt and splits one item off to the side.
brass_tunnel: Shares and sorts items between belts.
item_vault: Place several together for one huge chest.
item_hatch: Put it on a chest and click to drop off all your items.
packager: Packs what is in a chest into a cardboard box, ready to ship.
repackager: Joins the boxes of one order into a single delivery.
package_frogport: A frog that catches and sends boxes on chain conveyors.
stock_link: Shares what is in a chest with your whole stock network.
stock_ticker: Shows everything you have in stock and lets you order it.
redstone_requester: Orders the same things again at each redstone pulse.
factory_gauge: Keeps a set amount of an item in stock by itself.
filter: Lists the items a machine may take or must leave alone.
attribute_filter: Filters by what items have in common, like being food or being enchanted.
package_filter: Lets boxes through by the address written on them.
fluid_pipe: Moves water, lava, milk and more.
mechanical_pump: Pushes fluid through pipes. Faster rotation pumps more.
smart_fluid_pipe: Only lets the fluid you pick through.
fluid_valve: Opens and closes a pipe when a shaft turns it.
copper_valve_handle: Turn it by hand to open valves or move things a little.
fluid_tank: Stack them for one big tank, or heat it to make a boiler.
hose_pulley: Lowers a hose to drain or fill a whole lake.
item_drain: Empties buckets and bottles that pass over it.
spout: Fills buckets, bottles and food from above.
portable_fluid_interface: Fills or empties the tanks of a contraption that stops next to it.
steam_whistle: Put it on a boiler for a loud whistle.
mechanical_piston: Pushes and pulls a whole structure on a pole.
sticky_mechanical_piston: A piston that grabs the block in front of it.
piston_extension_pole: Each pole lets a mechanical piston reach one block further.
gantry_carriage: Slides along a gantry shaft with whatever you attach.
gantry_shaft: The rail that a gantry carriage moves on.
mechanical_bearing: Turns the whole structure attached to it.
clockwork_bearing: Turns clock hands to show the time of day.
rope_pulley: Lifts and lowers a structure on a rope.
elevator_pulley: Builds a real elevator with floors to choose from.
cart_assembler: Turns blocks on top of a minecart into a moving contraption.
controller_rail: A powered rail whose signal sets how fast the cart goes.
linear_chassis: Moves a whole row of blocks without glue on each one.
secondary_linear_chassis: A second kind of chassis that doesn't stick to the first.
radial_chassis: Holds the blocks around it on a turning structure.
sticker: Grabs or lets go of a block at each redstone pulse.
contraption_controls: Switches the machines on a moving contraption on and off.
portable_storage_interface: Loads and unloads a contraption that stops next to it.
redstone_contact: Gives a signal when another contact faces it, even on a moving contraption.
sail_frame: A bare sail for windmills. Lighter to look at, just as strong.
white_sail: Catches the wind on a windmill bearing.
super_glue: Click two corners to glue blocks into one contraption.
content_observer: Gives a signal when the item you picked is inside or passes by.
stockpile_switch: Gives a signal when a chest or tank gets full or empty.
display_link: Sends text and numbers to signs, boards and tubes.
display_board: A flipping board like at a train station.
nixie_tube: Shows glowing numbers or letters.
rose_quartz_lamp: Click it to switch it on. Only one in a group stays lit.
redstone_link: Sends redstone through the air, without wires.
analog_lever: A lever for any signal strength from 0 to 15.
placard: Frames an item. Click it with the same item for a redstone pulse.
pulse_repeater: Delays a short pulse for as long as you set.
pulse_extender: Keeps a short signal on for longer.
pulse_timer: Gives a pulse again and again, as often as you set.
powered_latch: Remembers whether it was last switched on or off.
powered_toggle_latch: Flips between on and off at each pulse.
linked_controller: A remote control for redstone links, in your hand.
electron_tube: Part of most of the smarter machines.
transmitter: Part of everything that works without wires.
clipboard: For notes, checklists, and copying a machine's settings.
copper_backtank: Holds air for diving. Spin it with a shaft to fill it.
netherite_backtank: A backtank that is as tough as netherite armor.
copper_diving_helmet: Breathe underwater with a backtank on your back.
netherite_diving_helmet: Wear the whole netherite set to walk through lava.
copper_diving_boots: Heavy boots to walk on the sea floor.
netherite_diving_boots: Heavy boots that also work at the bottom of a lava lake.
cardboard_helmet: Sneak in a full cardboard suit to look like a box.
cardboard_chestplate: Sneak in a full cardboard suit to look like a box.
cardboard_leggings: Sneak in a full cardboard suit to look like a box.
cardboard_boots: Sneak in a full cardboard suit to look like a box.
cardboard_sword: Bonk. It pushes mobs around but doesn't hurt much.
sand_paper: Polishes rose quartz. Hold it in one hand and the quartz in the other.
potato_cannon: Shoots your harvest at monsters.
extendo_grip: Lets you reach much further.
wand_of_symmetry: Mirrors every block you place. Great for big builds.
tree_fertilizer: Grows a sapling even in a tight space.
crafting_blueprint: Hang it on a wall to craft a recipe with one click.
minecart_coupling: Chains two minecarts together.
empty_schematic: A blank plan. Save a build on it at a Schematic Table.
schematic_and_quill: Marks a build and saves it as a plan.
schematicannon: Builds a saved plan for you, block by block.
schematic_table: Writes your saved plans onto empty schematics.
brown_toolbox: Place it nearby and your hotbar refills from it.
zinc_ingot: Smelt raw zinc in a furnace. You find zinc ore underground.
brass_ingot: Mix copper and zinc in a heated basin.
andesite_alloy: Made of andesite and iron or zinc nuggets. You need a lot of it.
iron_sheet: Press an iron ingot under a Mechanical Press.
sturdy_sheet: Made of powdered obsidian, lava and two presses. Needed for trains.
pulp: Mix water with plants in a basin. It dries into cardboard.
cardboard: Press pulp under a Mechanical Press.
precision_mechanism: Add a cogwheel, a large cogwheel and a nugget to a golden sheet, five times over.
experience_nugget: Comes from crushing ore. Use it for experience.
blaze_cake: Feed it to a blaze burner for its hottest flame.
sweet_roll: Pour milk over bread with a Spout.
chocolate_glazed_berries: Pour chocolate over sweet berries with a Spout.
honeyed_apple: Pour honey over an apple with a Spout.
builders_tea: Mix dried leaves, milk and water in a heated basin.
chocolate_bucket: Mix milk, sugar and cocoa beans in a heated basin, then fill a bucket.
honey_bucket: Fill a bucket with honey from a pipe or tank.
track: Made of slabs and iron or zinc nuggets in a few machine steps. Your railway starts here.
track_station: Where trains stop, and where you build them.
track_signal: Keeps trains from crashing into each other.
track_observer: Gives a signal when a train passes over it.
controls: Put it in your train to drive it.
schedule: Tells a train's driver where to go and when to leave.
train_door: Slides open when the train stops at a station.
andesite_casing: Use andesite alloy on a stripped log.
brass_casing: Use a brass ingot on a stripped log.
copper_casing: Use a copper ingot on a stripped log.
railway_casing: Use a sturdy sheet on a brass casing.
""",
    "create_connected": """
encased_chain_cogwheel: A chain drive with a cogwheel built in.
crank_wheel: A cogwheel you turn by hand.
large_crank_wheel: A large cogwheel you turn by hand.
parallel_gearbox: A gearbox whose sides all turn the same way.
inverted_clutch: A clutch that only passes rotation while it has a signal.
inverted_gearshift: A gearshift that reverses while it has no signal.
kinetic_bridge: Joins two separate machines and shares a set amount of power.
kinetic_battery: Stores rotation for later.
sequenced_pulse_generator: Plays back a pattern of redstone pulses that you program.
inventory_access_port: Reach a chest from the other side of this block.
inventory_bridge: Joins two chests so machines see them as one.
dashboard: A small display for a vehicle's control desk.
linked_transmitter: A button or lever with a redstone link inside.
control_chip: Part of the smartest machines in Create: Connected.
six_way_gearbox: A gearbox with a shaft on all 6 sides. Top and bottom turn at half speed.
cross_connector: Lets two shafts cross without touching.
overstress_clutch: Lets go when your machines ask for too much power.
shear_pin: Breaks when your machines ask for too much power, and saves the rest.
centrifugal_clutch: Only passes rotation that is fast enough.
freewheel_clutch: Only passes rotation in one direction.
brass_gearbox: A gearbox where you choose which way each side turns.
brake: Stops all the machines on its line while it has a signal.
item_silo: An item vault that stands upright.
fluid_vessel: A fluid tank that lies on its side.
brass_chute: A faster chute that moves whole stacks.
redstone_link_wildcard: Put it in a redstone link to hear every channel.
empty_fan_catalyst: Fill it with lava, water or fire to give a fan that power.
fan_blasting_catalyst: Makes a fan smelt things, without lava lying around.
fan_smoking_catalyst: Makes a fan cook food, without an open fire.
fan_splashing_catalyst: Makes a fan wash things, without water lying around.
fan_haunting_catalyst: Makes a fan haunt things, without soul fire lying around.
""",
    "createdieselgenerators": """
engine_piston: The heart of every diesel engine.
engine_silencer: Use it on a diesel engine to make it quiet.
engine_turbocharger: Use it on a diesel engine to make it faster.
distillation_controller: Put it under a stack of tanks to split crude oil into fuels.
lighter: Fill it with fuel at a Spout, then light things on fire.
chemical_sprayer: Fill it with a fluid at a Spout and spray it.
chemical_sprayer_lighter: A sprayer that lights the fuel. In other words, a flamethrower.
oil_scanner: Shows whether there is crude oil under you.
burner: Burns liquid fuel to heat a basin or boiler.
chemical_turret: A sprayer you can mount and aim.
diesel_engine: Turns liquid fuel into rotation.
large_diesel_engine: More engine, more power. Place several in a row.
huge_diesel_engine: The strongest engine. It turns a shaft next to it.
basin_lid: Closes a basin so things inside can ferment.
pumpjack_bearing: The hinge that a pumpjack swings on.
pumpjack_head: The nodding front of a pumpjack.
pumpjack_hole: Place it over an oil pipe that goes down to bedrock.
pumpjack_crank: Moves the pumpjack up and down.
canister: Carries fluid and keeps it when you pick it up.
bulk_fermenter: Ferments plants into ethanol in large amounts.
oil_barrel: Stores fluid. Stack them for a bigger one.
asphalt_block: Walk and drive faster on it.
plant_oil_bucket: Press seeds in a basin, then fill a bucket.
crude_oil_bucket: Pump it from deep underground with a pumpjack.
biodiesel_bucket: Mix plant oil and ethanol in a basin.
diesel_bucket: Split crude oil in a distillation tower. The best fuel for engines.
gasoline_bucket: Split crude oil in a distillation tower. The best fuel for thrusters.
ethanol_bucket: Ferment sugar, apples or potatoes with bone meal under a basin lid.
hammer: Flattens metal and breaks things into pieces by hand.
wire_cutters: Cuts sheets into wire by hand.
entity_filter: Picks which animals, monsters or players a machine reacts to.
mold: Cut it from an iron sheet with a Mechanical Saw. It shapes what you press.
""",
    "createbigcannons": """
cannon_loader: Pushes shells and powder into a cannon for you.
ram_head: Put it on a loader's pole to push things into a cannon.
worm_head: Put it on a loader's pole to pull things out of a cannon.
cannon_mount: Holds and aims a cannon. Power it to fire.
cannon_mount_extension: Lets a cannon mount hold a bigger cannon.
fixed_cannon_mount: A simple mount that keeps a cannon pointing one way.
cannon_carriage: A cannon on wheels that you can push around.
cannon_drill: Bores out a freshly cast cannon.
cannon_builder: Puts the layers of built-up cannons together.
solid_shot: A heavy ball that punches through wood and thin walls.
he_shell: Explodes. Needs a fuze.
shrapnel_shell: Bursts into bullets in the air. Needs a fuze.
ap_shot: Goes straight through armor and thick walls.
ap_shell: Breaks through a wall, then explodes inside.
fluid_shell: Splashes the fluid you filled it with over the target.
smoke_shell: Covers the target in thick smoke.
bag_of_grapeshot: A bag of small shot for close range.
mortar_stone: Flies far and bursts when it lands. Too much powder breaks it.
drop_mortar_shell: Drop it into a drop mortar and it fires by itself.
powder_charge: The powder that launches a shell. More of it shoots further.
big_cartridge: Holds strong powder for one shot. You can fill it again.
impact_fuze: Sets a shell off when it hits something, most of the time.
timed_fuze: Sets a shell off after the time you set.
proximity_fuze: Sets a shell off when it gets close to its target.
delayed_impact_fuze: Sets a shell off a moment after it hits.
wired_fuze: Sets a shell off with a redstone signal.
inertia_fuze: Sets a shell off when it hits something, even at an angle.
""",
    "create_radar": """
binoculars: Look through them to point your cannons at a target.
monitor: Shows everything your radar sees.
data_link: Connects the parts of a radar station.
radar_bearing: Turns your radar dish. Build the radar on top of it.
directional_jammer: Blinds enemy radars in one direction.
radar_receiver_block: The middle of a radar. It picks up the signal.
radar_dish_block: Add more of these to see further.
radar_plate_block: Add more of these to see further.
radar_filter_item: Picks which kinds of mobs show up on the monitor.
ident_filter_item: Lists friends that your cannons must never aim at.
target_filter_item: Lets your cannons aim by themselves, and says at what.
radar_safe_zone_designator: Marks an area where your cannons won't shoot.
auto_yaw_controller: Turns a cannon left and right toward its target.
auto_pitch_controller: Tilts a cannon up and down toward its target.
fire_controller: Gives a signal when the cannon is on target.
network_filterer: Holds the filters of your radar station.
plane_radar: A small radar for the nose of an airship. It sees 256 blocks ahead.
identification_transponder: Tells other radars who your ship belongs to.
radar_warning_receiver: Beeps when a radar has seen your ship.
sky_radar: A radar that looks for things in the air.
sonar_bearing: Turns your sonar. Build it like a radar.
sonar_sensor: The part that listens underwater.
""",
    "numismatics": """
spur: The smallest coin. Take it out at the bank or trade for it.
bevel: A coin worth 8 spurs. Take it out at the bank or trade for it.
sprocket: A coin worth 16 spurs. Take it out at the bank or trade for it.
cog: A coin worth 64 spurs. Take it out at the bank or trade for it.
crown: A coin worth 512 spurs. Take it out at the bank or trade for it.
sun: The biggest coin, worth 4,096 spurs. Save up for this one.
banking_guide: Use it on a Blaze Burner to make a Blaze Banker.
andesite_depositor: Pay one kind of coin for a redstone pulse.
brass_depositor: Pay any price for a redstone pulse. Good for doors and rides.
vendor: Your own shop in one block. Set an item and a price.
salepoint: Sells things straight from your machines and tanks.
white_card: Pays from a bank account instead of with coins.
white_id_card: Shows who you are, so doors and shops can trust you.
white_authorized_card: Lets others pay from an account, up to a limit you set.
""",
    "aeronautics": """
white_envelope: The skin of a balloon. Fill it with hot air to float.
adjustable_burner: Makes hot air for your balloon. Redstone sets the flame.
steam_vent: Fills a balloon with steam from a boiler.
propeller_bearing: Glue blades on it to build your own propeller.
gyroscopic_propeller_bearing: A propeller bearing that keeps your ship level.
smart_propeller: Pushes your ship and tilts itself to keep facing up.
andesite_propeller: Spin it to push your ship.
wooden_propeller: Spin it to push your ship. A light and simple one.
mounted_potato_cannon: A potato cannon for the deck of your ship.
levitite_blend_bucket: Pour it out and let it set into levitite, a stone that floats.
aviators_goggles: Goggles for pilots. They show how your machines are doing.
""",
    "simulated": """
physics_assembler: Turns the blocks glued to it into a real moving ship.
swivel_bearing: A hinge that turns freely or with a shaft.
rope_winch: Winds a rope in and out.
rope_connector: A hook to tie a rope to.
rope_coupling: Ties two things together with rope.
iron_handle: Grab it to pull or carry a small ship by hand.
copper_handle: Grab it to pull or carry a small ship by hand.
directional_gearshift: Sends rotation one way or the other with redstone.
torsion_spring: Winds up and turns back when you let go.
auger_shaft: Moves items along inside a turning screw.
auger_cog: An auger with a cogwheel to drive it.
red_portable_engine: Burns fuel to turn a shaft. Small enough for any ship.
laser_pointer: Shines a beam that sensors can see. Don't look into it.
laser_sensor: Gives a signal when a laser hits it.
velocity_sensor: Gives a signal for how fast your ship moves.
altitude_sensor: Gives a signal for how high your ship flies.
gimbal_sensor: Gives a signal for how far your ship tilts.
navigation_table: Points your ship toward a place on a map or compass.
optical_sensor: Sees how far away the next block is.
docking_connector: Locks two ships together so they can share items and power.
analog_transmission: Changes speed with the strength of a redstone signal.
steering_wheel: Steer your ship by hand.
throttle_lever: Sets the power of your engines by hand.
linked_typewriter: Fly your ship with the keys of your keyboard.
directional_linked_receiver: Gives a stronger signal when it points at its transmitter.
modulating_linked_receiver: Gives a stronger signal the closer its transmitter is.
redstone_accumulator: Slowly raises or lowers a signal.
redstone_inductor: Smooths out a signal that jumps around.
redstone_magnet: Pulls or pushes other magnets while it has a signal.
contraption_diagram: Shows your ship's weight, balance and thrust.
spring: Joins two blocks with a bouncy spring.
gyroscopic_mechanism: Part of everything that keeps a ship level.
engine_assembly: Part of the portable engine.
honey_glue: Glues blocks together into one ship.
plunger_launcher: Shoots a plunger that pulls ships around.
""",
    "aeroworks": """
gyroscope: Keeps your ship from tipping over.
joystick: Steer in every direction with one stick.
mechanical_servo: Turns to the exact angle a signal asks for.
stepper_servo: Turns to an exact angle in small steps.
control_desk: A desk with sockets for levers, buttons and screens.
control_stand: A small stand with a socket for your controls.
lever_module: A lever that fits in a control desk.
button_panel_module: A row of buttons for a control desk.
button_keypad_module: A keypad for a control desk.
joystick_module: A small joystick for a control desk.
button_module: One button for a control desk.
wheel_module: A steering wheel for a control desk.
throttle_quadrant_module: A set of throttles for a control desk.
yoke_module: A pilot's yoke for a control desk.
pedal_module: Foot pedals for a control desk.
""",
    "createpropulsion": """
hydropump: Pushes a boat with a strong jet of water.
rcs_thruster: Small jets that turn and steady your ship.
single_rcs_thruster: One small jet for careful steering.
thruster: Burns liquid fuel to push your ship.
ion_thruster: Pushes with electric power instead of fuel.
vector_thruster: A thruster that swings to steer.
liquid_vector_thruster: A liquid fuel thruster that swings to steer.
solid_fuel_thruster: Burns solid fuel. Simple and strong.
redstone_converter: Turns one kind of signal into another for your thrusters.
redstone_transmission: Sets its speed by redstone.
solid_burner: Burns coal and wood to heat what is above it.
liquid_burner: Burns liquid fuel to heat what is above it.
stirling_engine: Turns heat into rotation.
platinum_ingot: Smelt crushed raw platinum in a furnace.
platinum_pipe: Carries the fuels that would ruin a copper pipe.
platinum_fluid_tank: Stores strong rocket fuel safely.
platinum_fluid_vessel: A platinum tank that lies on its side.
coral_generator: Makes electric power for your ion thrusters.
cable: Carries electric power.
cable_relay: Joins cables together over a distance.
lidar: Scans the ground ahead with a laser.
pine_resin: Crush spruce logs to get it. Turpentine is made from it.
vector_core: Put it in a thruster so its push never spins your ship.
hush_kit: Makes a thruster much quieter.
turpentine_bucket: Mix pine resin and water. The first fuel for your thrusters.
oxidizer_bucket: Mix nether wart, iron nuggets and water.
hydrazine_bucket: Mix redstone, blaze powder and water in a heated basin.
""",
    "offroad": """
borehead_bearing: Turns a drill head for your tunnel digger.
rockcutting_wheel: Put it on a borehead to cut through stone.
wheel_mount: Put a tire on it and drive.
small_tire: A small wheel for smooth ground.
tire: A wheel for any ground.
large_tire: A big wheel for rough ground.
monstrous_tire: A giant wheel that rolls over everything.
""",
    "loconautics": """
bearing_axle: The wheels that drive your train and steer it.
turntable_bearing: Turns a plate to an exact angle, like a train turntable.
knuckle: Couples two train cars when they touch.
transmission: Turns a speed signal into rotation.
hose_winch: Winds a hose in and out to fill your train.
hose_nozzle: The end of the hose. Plug it into a tank.
hose: Carries fluid from a winch to a nozzle.
locomotive_gauge: Shows one value of your boiler.
locomotive_valve: A hand wheel for a safety valve.
gauge_lever: Sets a redstone link from the gauge panel.
gauge_switch: Turns a redstone link on or off from the gauge panel.
""",
    "cgs": """
flintlock: One shot, then reload. Everyone's first gun.
revolver: Six quick shots before you reload.
shotgun: Strong up close, weak far away.
nailgun: Shoots nails with air pressure.
gatling: Spins up and shoots very fast.
blazegun: Sprays fire at whatever is in front of you.
launcher: Fires rockets.
hammer: A heavy hammer with an engine behind it.
spear: Keeps enemies at a distance. Cheap to make.
frag_grenade: Throw it and take cover.
tank_empty: Fill it at a Spout to feed the guns that need fuel.
scope: Aim further. Put it on a gun.
stock: Steadies your gun.
bayonet: A blade for the front of your gun.
big_bayonet: A bigger blade for the front of your gun.
flintlock_long_barrel: Makes a flintlock shoot straighter and further.
blunderbuss_barrel: Turns a flintlock into a small shotgun.
blunderbuss_barrel_long: A blunderbuss barrel with more reach.
flintlock_chambers: Gives a flintlock more shots before it reloads.
long_barrel: Makes a revolver shoot straighter and further.
round_belt: Feeds a gun from a long belt of rounds.
auto_fire: Hold the trigger to keep shooting.
shotgun_drum: Holds more shells.
shotgun_pump: Loads the next shell faster.
shotgun_long_barrel: Keeps the shot together over a distance.
shotgun_spread_barrel: Spreads the shot wide.
gatling_drum: Holds more rounds for the gatling gun.
nailgun_splitter: Shoots several nails at once.
launcher_auto: Fires one rocket after the other.
ballistazooka: Turns the launcher into a giant crossbow.
hammer_chamber: Gives the hammer an extra kick.
paper_shot: The simplest ammo, for flintlocks.
nail: Ammo for the nailgun.
nail_steel: Stronger ammo for the nailgun.
""",
    "handson_fishing": """
rod: The bare rod. Fit a reel, a line and a float on it.
angler_journal: Keeps track of every fish you have caught.
quill_float: A light float made from a feather.
duck_float: A little rubber duck that bobs when a fish bites.
glow_line: Add a glow ink sac to one of the other lines.
glow_float: Add a glow ink sac to one of the other floats.
""",
    "sophisticatedbackpacks": """
backpack: Made of leather, string and a chest. Wear it on your back.
netherite_backpack: The biggest backpack. It doesn't burn in lava.
pickup_upgrade: Puts what you pick up straight into the backpack.
advanced_pickup_upgrade: Pickup, with more ways to choose what goes in.
filter_upgrade: Chooses what pipes and hoppers may move in and out.
advanced_filter_upgrade: Filter, with more ways to choose.
magnet_upgrade: Pulls nearby items into the backpack.
advanced_magnet_upgrade: Magnet, with more reach and more ways to choose.
feeding_upgrade: Feeds you from the backpack when you get hungry.
advanced_feeding_upgrade: Feeding, and you choose what it feeds you and when.
compacting_upgrade: Packs nuggets into ingots and ingots into blocks.
advanced_compacting_upgrade: Compacting, for recipes that fill the whole crafting grid too.
void_upgrade: Destroys the items you pick, so junk never fills your bag.
advanced_void_upgrade: Void, with more ways to choose. Handle with care.
restock_upgrade: Click a chest to fill your backpack from it.
advanced_restock_upgrade: Restock, with more ways to choose.
deposit_upgrade: Click a chest to empty your backpack into it.
advanced_deposit_upgrade: Deposit, with more ways to choose.
refill_upgrade: Refills your hotbar from the backpack as you build.
advanced_refill_upgrade: Refill, and you choose the slots.
everlasting_upgrade: Your backpack never disappears, even in fire or the void.
smelting_upgrade: A furnace inside your backpack.
auto_smelting_upgrade: A furnace that fills and empties itself.
smoking_upgrade: A smoker inside your backpack.
blasting_upgrade: A blast furnace inside your backpack.
crafting_upgrade: A crafting table inside your backpack.
stonecutter_upgrade: A stonecutter inside your backpack.
stack_upgrade_tier_1: Every slot holds bigger stacks.
stack_upgrade_tier_2: Every slot holds even bigger stacks.
stack_upgrade_tier_3: Every slot holds huge stacks.
stack_upgrade_tier_4: Every slot holds the biggest stacks there are.
jukebox_upgrade: Music wherever you go.
tool_swapper_upgrade: Hands you the right tool for the block you hit.
tank_upgrade: Carries fluid in your backpack.
battery_upgrade: Carries electric power in your backpack.
pump_upgrade: Moves fluid in and out of the backpack's tank.
xp_pump_upgrade: Stores your experience in the backpack's tank.
anvil_upgrade: An anvil inside your backpack.
smithing_upgrade: A smithing table inside your backpack.
""",
    "xercapaint": """
item_palette: Holds your paints. Add dyes to it to fill it.
item_easel: Put a canvas on it and paint.
item_canvas: Paint a picture on it, pixel by pixel.
item_canvas_glass: Paint on glass and let the light through.
""",
    "immersive_paintings": """
painting: Hang any picture you like on the wall, even your own.
glow_painting: A painting that shines in the dark.
graffiti: Spray a picture on any wall.
glow_graffiti: Graffiti that shines in the dark.
""",
    "etched": """
music_label: Write a song's name on it at an Etching Table.
blank_music_disc: Melt down an old music disc in a furnace.
jukebox_minecart: A jukebox on rails.
boombox: Carry your music with you.
album_cover: Holds several discs that play one after the other.
etching_table: Makes your own music discs.
album_jukebox: Plays whole albums, or a chest full of discs.
radio: Plays online radio stations.
""",
    "vista": """
television: Plays cassettes and shows what a viewfinder sees.
viewfinder: A camera. Link it to a television.
projector: Throws a picture on the wall.
mirror: Shows a real reflection.
hollow_cassette: Links a television to a viewfinder.
picture_tape: Plays your own pictures on a television.
""",
    "minecraft": """
sugar_cane: Plant it next to water. Grows in Summer.
cocoa_beans: Plant them on jungle logs. Grows in Summer.
apple: Falls from oak trees at any time of year.
nether_wart: Plant it on soul sand. Grows all year round.
glow_berries: Hang them from a ceiling. Grows all year round.
dandelion: Found in most grassy places.
poppy: Found in most grassy places. Iron golems drop them too.
blue_orchid: Look in swamps.
allium: Look in flower forests and meadows.
azure_bluet: Look in plains, meadows and flower forests.
red_tulip: Look in plains and flower forests.
orange_tulip: Look in plains and flower forests.
white_tulip: Look in plains and flower forests.
pink_tulip: Look in plains and flower forests.
oxeye_daisy: Look in plains, meadows and flower forests.
cornflower: Look in plains, meadows and flower forests.
lily_of_the_valley: Look in forests and flower forests.
torchflower: Grow it from seeds that a sniffer digs up. Grows in Summer.
pitcher_plant: Grow it from pods that a sniffer digs up. Grows in Summer.
wither_rose: Grows where the Wither kills a mob.
pink_petals: Cover the ground in cherry groves.
spore_blossom: Hangs from the ceiling in lush caves.
sunflower: Look in sunflower plains. It faces the sunrise.
lilac: Look in forests.
rose_bush: Look in forests.
peony: Look in forests.
oak_sapling: Break oak leaves. Grows all year round.
spruce_sapling: Break spruce leaves. Grows in Autumn, Winter and Spring.
birch_sapling: Break birch leaves. Grows in Spring and Autumn.
jungle_sapling: Break jungle leaves. Grows in Summer.
acacia_sapling: Break acacia leaves. Grows in Summer.
dark_oak_sapling: Break dark oak leaves. Plant four in a square, in Autumn.
cherry_sapling: Break cherry leaves. Grows in Spring.
mangrove_propagule: Hangs under mangrove leaves. Grows in Summer.
azalea: Look above lush caves, or use bone meal on moss.
flowering_azalea: Look above lush caves, or use bone meal on moss.
cod_bucket: Use a water bucket on a cod.
salmon_bucket: Use a water bucket on a salmon.
pufferfish_bucket: Use a water bucket on a pufferfish. It stings.
tropical_fish_bucket: Use a water bucket on a tropical fish in warm seas.
tadpole_bucket: Breed frogs with slimeballs, then scoop up a tadpole.
axolotl_bucket: Use a water bucket on an axolotl in a lush cave.
rotten_flesh: Dropped by zombies.
bone: Dropped by skeletons.
string: Dropped by spiders.
spider_eye: Dropped by spiders and witches.
gunpowder: Dropped by creepers.
ender_pearl: Dropped by endermen.
slime_ball: Dropped by slimes in swamps and deep caves.
blaze_rod: Dropped by blazes in Nether fortresses.
magma_cream: Dropped by magma cubes.
ghast_tear: Dropped by ghasts in the Nether.
phantom_membrane: Dropped by phantoms, which come if you don't sleep.
prismarine_shard: Dropped by guardians at ocean monuments.
prismarine_crystals: Dropped by guardians at ocean monuments.
shulker_shell: Dropped by shulkers in End cities.
breeze_rod: Dropped by the breeze in trial chambers.
rabbit_foot: Sometimes dropped by rabbits.
rabbit_hide: Dropped by rabbits.
leather: Dropped by cows.
feather: Dropped by chickens.
ink_sac: Dropped by squid.
glow_ink_sac: Dropped by glow squid in dark water.
turtle_scute: A baby turtle drops one when it grows up.
armadillo_scute: Use a brush on an armadillo.
honeycomb: Use shears on a full bee nest. Put a campfire under it first.
nether_star: Dropped by the Wither.
music_disc_13: Look in dungeon, mansion and ancient city chests.
music_disc_cat: Look in dungeon, mansion and ancient city chests.
music_disc_otherside: Look in stronghold, dungeon and ancient city chests.
music_disc_5: Craft it from 9 disc fragments out of ancient cities.
music_disc_pigstep: Look in bastion chests.
music_disc_relic: Brush suspicious gravel in trail ruins.
music_disc_creator: Look in ominous vaults in trial chambers.
music_disc_creator_music_box: Look in pots in trial chambers.
music_disc_precipice: Look in vaults in trial chambers.
flow_pottery_sherd: Look in vaults and pots in trial chambers.
guster_pottery_sherd: Look in vaults and pots in trial chambers.
scrape_pottery_sherd: Look in vaults and pots in trial chambers.
coast_armor_trim_smithing_template: Look in shipwreck chests.
eye_armor_trim_smithing_template: Look in stronghold chests.
snout_armor_trim_smithing_template: Look in bastion chests.
rib_armor_trim_smithing_template: Look in Nether fortress chests.
spire_armor_trim_smithing_template: Look in End city chests.
tide_armor_trim_smithing_template: Sometimes dropped by an elder guardian.
flow_armor_trim_smithing_template: Look in ominous vaults in trial chambers.
bolt_armor_trim_smithing_template: Look in vaults in trial chambers.
netherite_upgrade_smithing_template: Look in bastion chests.
totem_of_undying: Dropped by evokers in mansions and raids. It saves your life once.
elytra: Hangs in the ship of an End city.
trident: Dropped by drowned that carry one.
heart_of_the_sea: Follow a treasure map and dig up the chest.
nautilus_shell: Fish for it, or take it from a drowned that holds one.
enchanted_golden_apple: Look in mineshaft, bastion and mansion chests.
heavy_core: Look in ominous vaults in trial chambers. It's rare.
echo_shard: Look in ancient city chests.
sniffer_egg: Brush suspicious sand in warm ocean ruins.
dragon_breath: Use a glass bottle on the dragon's purple breath.
goat_horn: Let a goat charge into a tree or a rock.
saddle: Look in chests, fish for it, or take it from a ravager.
name_tag: Look in chests, fish for it, or craft it from black dye, string and cardboard.
wither_skeleton_skull: Sometimes dropped by wither skeletons in Nether fortresses.
dragon_head: Sits on the front of the ship in an End city.
ochre_froglight: Let a frog from a mild biome eat a tiny magma cube.
verdant_froglight: Let a frog from a cold biome eat a tiny magma cube.
pearlescent_froglight: Let a frog from a warm biome eat a tiny magma cube.
iron_horse_armor: Look in village, fortress and jungle temple chests.
golden_horse_armor: Look in village, fortress and jungle temple chests.
diamond_horse_armor: Look in village, fortress and jungle temple chests.
globe_banner_pattern: Buy it from a master cartographer.
piglin_banner_pattern: Look in bastion chests.
flow_banner_pattern: Look in ominous vaults in trial chambers.
guster_banner_pattern: Look in vaults in trial chambers.
ancient_debris: Mine it deep in the Nether with a diamond pickaxe.
ominous_bottle: Dropped by pillager captains.
white_dye: Craft it from bone meal or a lily of the valley.
light_gray_dye: Craft it from an azure bluet, oxeye daisy or white tulip.
gray_dye: Craft it from black and white dye.
black_dye: Craft it from an ink sac or a wither rose.
brown_dye: Craft it from cocoa beans.
red_dye: Craft it from a poppy, red tulip, rose bush or beetroot.
orange_dye: Craft it from an orange tulip, or red and yellow dye.
yellow_dye: Craft it from a dandelion or sunflower.
lime_dye: Craft it from green and white dye, or smelt a sea pickle.
green_dye: Smelt a cactus in a furnace.
cyan_dye: Craft it from a pitcher plant, or blue and green dye.
light_blue_dye: Craft it from a blue orchid, or blue and white dye.
blue_dye: Craft it from a cornflower or lapis lazuli.
purple_dye: Craft it from red and blue dye.
magenta_dye: Craft it from an allium or lilac.
pink_dye: Craft it from a peony, pink tulip or pink petals.
white_wool: Shear a white sheep, or craft it from string.
conduit: Breathe and see underwater near it. Made of nautilus shells and a heart of the sea.
beacon: Gives everyone nearby a power. Made of a nether star, glass and obsidian.
mace: Hits harder the further you fall. Made of a heavy core and a breeze rod.
recovery_compass: Points to where you last died. Made of echo shards and a compass.
end_crystal: Four of them bring the dragon back. Made of an eye of ender, a ghast tear and glass.
sentry_armor_trim_smithing_template: Look in pillager outpost chests.
dune_armor_trim_smithing_template: Look in desert pyramid chests.
wild_armor_trim_smithing_template: Look in jungle temple chests.
ward_armor_trim_smithing_template: Look in ancient city chests.
silence_armor_trim_smithing_template: Look in ancient city chests. It's very rare.
vex_armor_trim_smithing_template: Look in woodland mansion chests.
wayfinder_armor_trim_smithing_template: Brush suspicious gravel in trail ruins.
shaper_armor_trim_smithing_template: Brush suspicious gravel in trail ruins.
raiser_armor_trim_smithing_template: Brush suspicious gravel in trail ruins.
host_armor_trim_smithing_template: Brush suspicious gravel in trail ruins.
burn_pottery_sherd: Brush suspicious gravel in trail ruins.
danger_pottery_sherd: Brush suspicious gravel in trail ruins.
friend_pottery_sherd: Brush suspicious gravel in trail ruins.
heart_pottery_sherd: Brush suspicious gravel in trail ruins.
heartbreak_pottery_sherd: Brush suspicious gravel in trail ruins.
howl_pottery_sherd: Brush suspicious gravel in trail ruins.
sheaf_pottery_sherd: Brush suspicious gravel in trail ruins.
archer_pottery_sherd: Brush suspicious sand in a desert pyramid.
miner_pottery_sherd: Brush suspicious sand in a desert pyramid.
prize_pottery_sherd: Brush suspicious sand in a desert pyramid.
skull_pottery_sherd: Brush suspicious sand in a desert pyramid.
arms_up_pottery_sherd: Brush suspicious sand in a desert well.
brewer_pottery_sherd: Brush suspicious sand in a desert well.
angler_pottery_sherd: Brush suspicious sand in warm ocean ruins.
shelter_pottery_sherd: Brush suspicious sand in warm ocean ruins.
snort_pottery_sherd: Brush suspicious sand in warm ocean ruins.
blade_pottery_sherd: Brush suspicious gravel in cold ocean ruins.
explorer_pottery_sherd: Brush suspicious gravel in cold ocean ruins.
mourner_pottery_sherd: Brush suspicious gravel in cold ocean ruins.
plenty_pottery_sherd: Brush suspicious gravel in cold ocean ruins.
""",
    "meadow": """
alpine_poppy: Look in the alpine meadows.
delphinium: Look in the alpine meadows.
saxifrage: Look in the alpine meadows.
enzian: Look in the alpine meadows.
fire_lily: Look in the alpine meadows.
eriophorum: Look in the alpine meadows.
""",
    "naturalist": """
starfish_bucket: Use a water bucket on a starfish.
catfish_bucket: Use a water bucket on a catfish.
bass_bucket: Use a water bucket on a bass.
anglerfish_bucket: Use a water bucket on an anglerfish.
jellyfish_bucket: Use a water bucket on a jellyfish.
ray_bucket: Use a water bucket on a ray.
blobfish_bucket: Use a water bucket on a blobfish.
piranha_bucket: Use a water bucket on a piranha. It bites.
giant_isopod_bucket: Use a water bucket on a giant isopod.
duck_bucket: Use a water bucket on a duckling.
fur: Dropped by bears, lions, tigers and other furry animals.
tooth: Dropped by alligators, sharks, snakes, lions and tigers.
hide: Dropped by boars, elephants, rhinos and komodo dragons.
antler: Dropped by deer.
""",
    "aquaculture": """
goldfish: A lucky catch among the junk. Fish anywhere.
neptunium_ingot: Craft it from the nuggets you fish up as treasure.
tackle_box: Craft it from iron, a chest and green dye. It holds all your hooks.
""",
    "farmersdelight": """
roast_chicken: Craft the whole feast, place it, and take a serving with a bowl.
stuffed_pumpkin: Cook the whole feast, place it, and take a serving with a bowl.
honey_glazed_ham: Craft the whole feast, place it, and take a serving with a bowl.
shepherds_pie: Craft the whole feast, place it, and take a serving with a bowl.
""",
    "zenadesidelight": """
butter_chicken: Make the whole dish, place it, and take a serving with a bowl.
biryani: Make the whole dish, place it, and take a serving with a bowl.
""",
    "minersdelight": """
plate_of_fake_meatloaf: Make the whole feast, place it, and take a serving with a bowl.
plate_of_glazed_arachnid_limbs: Make the whole feast, place it, and take a serving with a bowl.
bowl_of_stuffed_squid: Make the whole feast, place it, and take a serving with a bowl.
bat_soup: Cook bat wings in a Cooking Pot. Better than it sounds.
baked_squid: Cook squid in a smoker or furnace.
""",
    "mynethersdelight": """
plate_of_striderloaf: Make the whole feast, place it, and take a serving with a bowl.
plate_of_ghasta_with_cream: Make the whole feast, place it, and take a serving with a bowl.
plate_of_stuffed_hoglin: Make the whole feast, place it, and take a serving with a bowl.
hoglin_hide: Dropped by hoglins.
ghasmati: Cut Ghasta on a Cutting Board. It grows all year round.
""",
    "ends_delight": """
dragon_leg_with_sauce: Make the whole feast, place it, and take a serving with a bowl.
steamed_dragon_egg: Make the whole feast, place it, and take a serving with a bowl.
dragon_meat_stew: Make the whole feast, place it, and take a serving with a bowl.
grilled_shulker: Make the whole feast, place it, and take a serving with a bowl.
dragon_tooth: Dropped by the Ender Dragon.
ender_noodle: Cook it in a Cooking Pot with Shulker Meat, Dried Endermite Meat and 7 more things.
""",
    "oceansdelight": """
bowl_of_guardian_soup: Make the whole feast, place it, and take a serving with a bowl.
""",
    "moredelight": """
omelette: Cook a cooked egg once more in a smoker or furnace.
""",
    "bakery": """
jam_roll: Make it at a Baker Station.
cornet: Fill Cornet Shells at a Baker Station.
""",
}
TEXT = {}
for _mod, _block in LINES.items():
    for _line in _block.strip().splitlines():
        _item, _, _text = _line.partition(": ")
        TEXT[f"{_mod}:{_item}"] = _text


def same(text, items, **words):
    """The same line for several items. {} is the item's plain name."""
    for item in items.split():
        TEXT[item] = text.format(item.split(":")[1].replace("_", " "), **words)


same("Catch one with a Capture Net.", " ".join("naturalist:" + i for i in (
    "butterfly caterpillar ant snail crab rat hedgehog scorpion").split()))
same("Look for starfish on the sea floor.", " ".join(f"naturalist:{c}_starfish" for c in ("red", "orange", "blue", "purple")))
for _text, _fish in {
    "Fish in cold oceans.": "atlantic_cod blackfish pacific_halibut pollock",
    "Fish in cold oceans and frozen rivers.": "pink_salmon",
    "Fish in cold oceans and in rivers.": "rainbow_trout",
    "Fish in any ocean that isn't warm.": "atlantic_halibut atlantic_herring",
    "Fish in dry places like deserts and savannas.": "bayad boulti capitaine synodontis",
    "Fish in rivers and lakes.": "smallmouth_bass bluegill brown_trout carp catfish gar minnow muskellunge perch",
    "Fish in the jungle.": "arapaima piranha tambaqui",
    "Fish on a mushroom island.": "brown_shrooma red_shrooma",
    "Fish in any ocean.": "jellyfish red_grouper tuna",
}.items():
    same(_text, " ".join("aquaculture:" + f for f in _fish.split()))
same("Sometimes dropped by a creeper that a skeleton shoots.", " ".join("minecraft:music_disc_" + d for d in (
    "blocks chirp far mall mellohi stal strad ward 11 wait").split()))
for _metal in ("cast_iron", "bronze", "steel"):
    _name = _metal.replace("_", " ")
    same("Cast it from molten {metal}, then bore it out with a Cannon Drill.", metal=_name, items=" ".join(
        f"createbigcannons:{_metal}_{part}" for part in ("cannon_barrel", "cannon_chamber", "autocannon_barrel")))
    same("Cast it from molten {metal}. It closes the back of the cannon.", metal=_name, items=f"createbigcannons:{_metal}_cannon_end")
    same("Cast it from molten {metal}, then finish it by hand. Load the cannon through it.", metal=_name, items=" ".join(
        f"createbigcannons:{_metal}_{part}" for part in ("sliding_breech", "screw_breech", "autocannon_breech")))
for _kind in ("cake", "cupcake", "glazed_cookie", "gateau"):
    for _taste in ("strawberry", "sweetberry", "apple", "chocolate"):
        _base = {"cake": "Blank Cake", "gateau": "Blank Cake"}.get(_kind, "Blank Cake cut into " + _kind.split("_")[-1] + "s")
        TEXT[f"bakery:{_taste}_{_kind}"] = f"Place a {_base} and use {'chocolate' if _taste == 'chocolate' else _taste + ' jam'} on it."
for _color in ("white light_gray gray black brown red orange yellow lime green cyan light_blue blue purple magenta pink").split():
    TEXT[f"minecraft:{_color}_concrete"] = f"Let {_color.replace('_', ' ')} concrete powder touch water."
    if _color != "white":
        TEXT[f"minecraft:{_color}_wool"] = f"Dye any wool with {_color.replace('_', ' ')} dye, or shear a sheep of that color."
for _brick in "pearl dean dusk umber scarlet verdant red blue".split():
    for _cut in ("short", "long", "tiled"):
        TEXT[f"createdeco:{_cut}_{_brick}_bricks"] = f"Cut {_brick} bricks at a Stonecutter."
for _sherd in ("clock_pottery_sherd", "hourglass_pottery_sherd", "ancient_armor_trim_smithing_template"):
    TEXT[f"yungscavebiomes:{_sherd}"] = "Feed a sand snapper prickly peaches in the lost caves, then brush up its gift."
for _shape in ("block beam board byte byte_panel fence fence_gate ghost_block half_layer vertical_half_layer stacked_half_layer half_panel ladder "
               "layer slice corner_slice trapdoor iron_trapdoor vertical_slice vertical_step slope vertical_slope slope_layer shaft cogwheel "
               "large_cogwheel fluid_pipe pane flat_pane box catwalk").split():
    TEXT[f"copycats:copycat_{_shape}"] = f"A {_shape.replace('_', ' ')} that looks like any block you use on it."
TEXT["copycats:copycat_ghost_block"] = "Looks like any block you use on it, but you can walk through it."
