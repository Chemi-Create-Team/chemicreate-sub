# Gas tank container / high-pressure separator: smooth dished heads (0.52.2)

- The dished heads were stacked octagon steps (model elements). Elements can only tilt about one axis, so the heads are now OBJ geometry: five octagon rings on an ellipse (depth fractions 0, .3, .55, .78, 1) joined by flat slanted quads and closed by a flat octagonal crown.
- Each end model (first/last/single) is a `neoforge:composite` of the shell elements and an OBJ (`models/block/gas_tank_container/heads/size_<w>_<cell>_<end>.obj`, material `head.mtl` → `#head`). Every head face is clipped (Sutherland–Hodgman) to the block's column, so each block of a 1×1–5×5 section draws its own share; normals by Newell's method, winding outward.
- The separator's models use the same OBJ files.
- Check: the clipped heads' projected area adds up to the full octagon for every width; all triangles wound to their normals; in-game views of 1×1 to 5×5 tanks lying and upright show no holes.

## 0.52.3: straight heads
- At the user's request the head is no longer curved: `HEAD_PROFILE` is one straight slant from the shell's octagon to a flat crown at half its size (8 flat trapezoids and the crown), still as the clipped OBJ.
