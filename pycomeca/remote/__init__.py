"""Remote (cloud P2P viper_p2p_v2) transport for the ICONA session.

Independent client re-implementation of the transport the official app uses to
reach the MSVF from outside the LAN: p2p/start SDP exchange, ICE connectivity,
and a libnice-compatible PseudoTCP reliable stream. On top of that stream the
existing synchronous ICONA client (`pycomeca.client.IconaClient`) runs unchanged.

Pure standard library. This package is optional and isolated: importing
`pycomeca` core never imports it, so the local path keeps zero dependencies.

The relay path was tested with an existing ViP binding on a 6741W.
First-time cloud enrollment is experimental and tested with simulated devices.
"""
