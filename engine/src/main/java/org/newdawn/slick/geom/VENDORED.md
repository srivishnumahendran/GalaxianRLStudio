# Vendored Slick2D geometry

These files are copied **unchanged** from the Slick2D library bundled with the
original game (`slick2D/src/org/newdawn/slick/geom/` and
`slick2D/src/org/newdawn/slick/util/FastTrig.java`, Slick Build #237).

The headless simulation uses them so that collision tests (`Shape.intersects`,
`Rectangle.intersects`) behave exactly as in the original desktop game. They
contain no OpenGL code. The bytecode was compared with the bundled
`slick2D/lib/slick.jar` (`javap -c`): the only differences are compiler
encodings (string concatenation and private-method invocation).

Slick2D was written by Kevin Glass and contributors and is distributed by its
authors under a BSD-style licence. The bundled copy in this repository does not
include a licence file; see `docs/ATTRIBUTION.md`.
